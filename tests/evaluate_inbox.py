"""Offline inbox prototype: conservative routing and source-bound Telugu summaries.
Uses existing hybrid bank evaluator. No access to an actual inbox, no network at inference."""
import re, json, pathlib
from collections import Counter
from evaluate_hybrid import process as bank, security, fasttext, promo, finance, valid_money

HEADER=re.compile(r"(?i)[A-Z]{2}-[A-Z0-9]{3,12}(?:-([PSTG]))?")
MED=re.compile(r"(?i)\b(?:hospital|clinic|doctor|appointment|medical|prescription|lab report|test report|medicine|medicines)\b")
GOV=re.compile(r"(?i)\b(?:income tax|tax return|ITR|aadhaar|pension|passport|government|voter ID)\b")
BILL=re.compile(r"(?i)\b(?:bill|EMI|recharge|outstanding|due amount)\b")
SERVICE=re.compile(r"(?i)\b(?:internet|broadband|electricity|water supply|service ticket|parcel|delivery|order|plan|outage|ticket|train|flight)\b")
PROMO_MORE=re.compile(r"(?i)\b(?:limited.time offer|special offer|discount|sale ends|unlimited Wi.Fi|joining fee|upgrade now|shop now|buy now|free OTT|exclusive deal)\b")
IMPORTANT=re.compile(r"(?i)\b(?:cancelled|canceled|rescheduled|failed|overdue|due on|credited|debited|disconnected|suspended|not received|not paid|unauthori[sz]ed|blocked|urgent|emergency|fraud)\b")
DAY=r"(tomorrow|today|Monday|Tuesday|Wednesday|Thursday|Friday|Saturday|Sunday)"
DATE=r"(\d{1,2}[-/]\d{1,2}[-/]\d{2,4}|\d{1,2}[- ](?:Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|Jul(?:y)?|Aug(?:ust)?|Sep(?:tember)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?)(?:[- ]\d{4})?|(?:January|February|March|April|May|June|July|August|September|October|November|December) \d{1,2}(?:, \d{4})?)"
CLOCK=r"(1[0-2]|[1-9])(?::([0-5]\d))?\s*(AM|PM)"
MONEY=r"(?:Rs\.?|INR|₹)\s*(\d+(?:,\d+)*(?:\.\d{1,2})?)"
DAYS=dict(zip("tomorrow today monday tuesday wednesday thursday friday saturday sunday".split(),"రేపు ఈరోజు సోమవారం మంగళవారం బుధవారం గురువారం శుక్రవారం శనివారం ఆదివారం".split()))
MONTHS=dict(zip("january february march april may june july august september october november december".split(),"జనవరి ఫిబ్రవరి మార్చి ఏప్రిల్ మే జూన్ జూలై ఆగస్టు సెప్టెంబర్ అక్టోబర్ నవంబర్ డిసెంబర్".split()))
MONTHS.update({k[:3]:v for k,v in list(MONTHS.items())})
def day(s):return DAYS[s.lower()]
def clock(h,m,ap):
    i=int(h)
    period=("అర్ధరాత్రి" if i==12 else "ఉదయం") if ap.upper()=="AM" else ("మధ్యాహ్నం" if i==12 or i<=3 else "సాయంత్రం" if i<=7 else "రాత్రి")
    return f"{period} {h} గంటలకు" if not m or m=="00" else f"{period} {h} గంటల {int(m)} నిమిషాలకు"
def date(s):
    # Preserve numeric order verbatim; do not infer locale from an ambiguous date.
    return re.sub(r"[A-Za-z]+",lambda x:MONTHS.get(x.group().lower(),x.group()),s)
def full(pattern,s):return re.fullmatch(pattern,s.strip(),re.I)
def personal(s):
    # Full matches only: extra clauses and negations never silently dropped.
    if re.search(r"[\u0c00-\u0c7f]",s) and not re.search(r"[A-Za-z]",s):
        return s.strip(),"original_telugu"
    if full(r"I['’]ll call you right back[.!]?",s):return "వెంటనే తిరిగి ఫోన్ చేస్తానని చెప్పారు.","template"
    if full(r"(?:Okay\s+)?free ayin(?:ka|aka) call me(?: anna)?[.!]?",s):return "ఖాళీ అయిన తర్వాత ఫోన్ చేయమన్నారు.","template"
    if full(r"Call me when you are free[.!]?",s):return "ఖాళీగా ఉన్నప్పుడు ఫోన్ చేయమన్నారు.","template"
    if full(r"I got a job offer today[.!]?",s):return "ఈరోజు ఉద్యోగ అవకాశం వచ్చిందని చెప్పారు.","template"
    if full(r"Please bring medicines for daddy[.!]?",s):return "నాన్నకు మందులు తీసుకురమ్మన్నారు.","template"
    if full(r"Don['’]t come today[.!]?",s):return "ఈరోజు రావద్దని చెప్పారు.","template"
    m=full(r"I will come home "+DAY+r" at "+CLOCK+r"[.!]?",s)
    if m:return f"{day(m[1])} {clock(*m.groups()[1:])} ఇంటికి వస్తానని చెప్పారు.","template"
    m=full(r"Please send me (\d+(?:\.\d{1,2})?) rupees "+DAY+r"[.!]?",s)
    if m:return f"{day(m[2])} {m[1]} రూపాయలు పంపమన్నారు.","template"
    return None,"fallback"
def service_summary(s):
    m=full(r"Your appointment (?:at the hospital|at the clinic|with Dr\. ([A-Za-z][A-Za-z .'-]{0,40}?)) is "+DAY+r" at "+CLOCK+r"[.!]?",s)
    if m:
        who=("డాక్టర్ "+m[1]+" దగ్గర") if m[1] else ("హాస్పిటల్‌లో" if "hospital" in s.lower() else "క్లినిక్‌లో")
        return f"{day(m[2])} {clock(*m.groups()[2:])} {who} అపాయింట్‌మెంట్ ఉందని సందేశం వచ్చింది."
    m=full(r"Your appointment on "+DAY+r" at "+CLOCK+r" has been canc(?:elled|eled)\. Do not visit the clinic\. We will contact you with a new date\.",s)
    if m:return f"{day(m[1])} {clock(*m.groups()[1:])} ఉన్న అపాయింట్‌మెంట్ రద్దయింది. క్లినిక్‌కు వెళ్లవద్దు. కొత్త తేదీ కోసం వాళ్లు సంప్రదిస్తారు."
    m=full(r"Your appointment has been rescheduled from "+DAY+r" to "+DAY+r" at "+CLOCK+r"[.!]?",s)
    if m:return f"అపాయింట్‌మెంట్ {day(m[1])} నుంచి {day(m[2])} {clock(*m.groups()[2:])}కి మార్చినట్లు సందేశం వచ్చింది."
    m=full(r"Your (electricity bill|water bill|internet bill|EMI) of "+MONEY+r" is due on "+DATE+r"[.!]?",s)
    if m and valid_money.fullmatch(m[2]):
        labels={"electricity bill":"కరెంటు బిల్లు","water bill":"నీటి బిల్లు","internet bill":"ఇంటర్నెట్ బిల్లు","emi":"ఈఎంఐ"}
        return f"{labels[m[1].lower()]} {m[2]} రూపాయలు. చెల్లించాల్సిన తేదీ {date(m[3])}."
    if full(r"Your income tax return has been processed[.!]?",s):return "మీ ఆదాయపు పన్ను రిటర్న్ ప్రాసెస్ అయిందని సందేశం వచ్చింది."
    m=full(r"Your (?:internet )?plan has been successfully changed effective "+DATE+r"[.!]?",s)
    if m:return f"మీ ప్లాన్ {date(m[1])} నుంచి మారిందని సందేశం వచ్చింది."
    if full(r"Your parcel will be delivered tomorrow[.!]?",s):return "మీ పార్సిల్ రేపు వస్తుందని సందేశం వచ్చింది."
    return None
def understand(sender,s,known=False,source="sms"):
    # known must be resolved by actual contact lookup, not the notification display name.
    result={"category":"unknown","summary":None,"mode":"fallback","hidden":False,"source":source,"sender":sender,"urgent":bool(IMPORTANT.search(s))}
    def set_result(cat,summary=None,mode="fallback",hidden=False):
        result.update(category=cat,summary=summary,mode=mode,hidden=hidden)
        return result
    # No raw OTP or account credentials in spoken output.
    if security.search(s):
        return set_result("security","రహస్య కోడ్ లేదా భద్రతకు సంబంధించిన సందేశం వచ్చింది.","safe_notice",True)
    if known:
        t,mode=personal(s)
        return set_result("personal",t,mode)
    header=HEADER.fullmatch(sender) if source=="sms" else None
    suffix=header[1].upper() if header and header[1] else None
    ft,conf=fasttext(s)
    # In mixed messages, a potentially important alert overrides marketing signals.
    advertising=bool(promo.search(s) or PROMO_MORE.search(s))
    if not result["urgent"] and header and ((suffix=="P" and advertising) or (advertising and ft=="PROMOTIONAL_SPAM" and conf>=.85)):
        return set_result("promotion","ప్రకటన సందేశం.","safe_notice",True)
    if not header:
        # Unknown numbers or WhatsApp names: never auto-hide based on finance-only classifier.
        return result
    if MED.search(s):cat="medical"
    elif BILL.search(s) and re.search(r"(?i)\b(?:due|overdue|pay|bill)\b",s):cat="bill"
    elif GOV.search(s) and not re.search(r"(?i)\b(?:credited|debited)\b",s):cat="government"
    elif finance.search(s):
        f=bank(sender,s)
        # The old bank summarizer can omit merchant, dates and additional instructions.
        # Preserve originals rather than reading incomplete summaries unless a strict full match.
        if f["kind"] in ("debit","credit","refund","reversal","failed","pending","balance","ambiguous","bill"):
            cat="financial" if f["kind"]!="bill" else "bill"
            m=full(MONEY+r" (?:has been )?(debited from|credited to) your (?:bank )?account[.!]?",s)
            if m and valid_money.fullmatch(m[1]) and f["amount"] is not None and f["kind"] in ("debit","credit"):
                t=f"{m[1]} రూపాయలు మీ ఖాతా నుంచి తీసినట్లు సందేశం వచ్చింది." if f["kind"]=="debit" else f"{m[1]} రూపాయలు మీ ఖాతాలో జమ అయినట్లు సందేశం వచ్చింది."
                return set_result(cat,t,"template")
        elif SERVICE.search(s):cat="service"
        else:cat="unknown"
    elif SERVICE.search(s):cat="service"
    elif suffix=="G":cat="government"
    else:cat="unknown"
    t=service_summary(s)
    return set_result(cat,t,"template" if t else "fallback")

def inbox(messages):
    results=[understand(**m) for m in messages]
    priority={"personal":0,"medical":1,"bill":2,"financial":3,"government":4,"service":5,"unknown":6,"promotion":7,"security":8}
    # Stable sort: incoming list is assumed newest first. Do not cap before classification.
    ordered=sorted(results,key=lambda x:(x["hidden"],not x["urgent"],priority[x["category"]]))
    counts=Counter(x["category"] for x in results)
    labels={"personal":"వ్యక్తిగత","medical":"వైద్య","bill":"బిల్లులకు సంబంధించిన","financial":"బ్యాంకు","government":"ప్రభుత్వ","service":"సేవలకు సంబంధించిన","unknown":"ఇతర","promotion":"ప్రకటన","security":"భద్రతా"}
    overview=f"మీకు {len(results)} సందేశాలు ఉన్నాయి. "+" ".join(f"{counts[k]} {labels[k]} సందేశాలు." for k in priority if counts[k])
    return {"counts":dict(counts),"overview":overview,"ordered":ordered}

# Handwritten functional and adversarial tests. Expected exact category and summary mode;
# additional assertions check dates, negation and no silent hiding of important messages.
cases=[
("Daddy","I'll call you right back.",True,"personal","template","తిరిగి ఫోన్"),
("Amma","Okay free ayinka call me anna",True,"personal","template","ఖాళీ"),
("Son","I will come home tomorrow at 6 PM.",True,"personal","template","సాయంత్రం 6"),
("Son","I will come home tomorrow at 6 AM.",True,"personal","template","ఉదయం 6"),
("Son","I will come home tomorrow at 12 AM.",True,"personal","template","అర్ధరాత్రి 12"),
("Son","I will come home tomorrow at 12 PM.",True,"personal","template","మధ్యాహ్నం 12"),
("Amma","రేపు ఇంటికి వస్తాను.",True,"personal","original_telugu","రేపు"),
("Friend","I got a job offer today!",True,"personal","template","ఉద్యోగ"),
("Daddy","Don't come today.",True,"personal","template","రావద్దు"),
("Daddy","I will not come home tomorrow at 6 PM.",True,"personal","fallback",None),
("Son","I will come home tomorrow at 6 PM. Bring my reports.",True,"personal","fallback",None),
("Son","Please send me 500 rupees tomorrow.",True,"personal","template","500"),
("AX-HOSPIT-S","Your appointment at the hospital is tomorrow at 10:30 AM.",False,"medical","template","10 గంటల 30"),
("AX-HOSPIT-S","Your appointment on Monday at 9 AM has been cancelled. Do not visit the clinic. We will contact you with a new date.",False,"medical","template","వెళ్లవద్దు"),
("AX-HOSPIT-S","Your appointment has been rescheduled from Monday to Tuesday at 4 PM.",False,"medical","template","మంగళవారం"),
("AX-HOSPIT-S","Your appointment at the hospital is tomorrow at 10:30 AM. Bring reports.",False,"medical","fallback",None),
("AX-POWERB-S","Your electricity bill of Rs. 2,450 is due on December 15.",False,"bill","template","2,450"),
("AX-BANKXX-S","Your EMI of Rs 4500 is due on December 15.",False,"bill","template","డిసెంబర్ 15"),
("AX-BANKXX-S","Your EMI of Rs 4500 is due on December 15. Late fee applies.",False,"bill","fallback",None),
("AX-ITDCPC-G","Your income tax return has been processed.",False,"government","template","పన్ను"),
("AX-ACTFBN-S","Your internet plan has been successfully changed effective 07-Dec-2026.",False,"service","template","07-డిసెంబర్-2026"),
("AX-DELIVR-S","Your parcel will be delivered tomorrow.",False,"service","template","రేపు"),
("AX-BANKXX-T","Rs 140 debited from your bank account.",False,"financial","template","140"),
("AX-BANKXX-T","Rs 500 credited to your bank account.",False,"financial","template","500"),
("AX-BANKXX-T","Rs 500 debited from your bank account. Balance Rs 7000.",False,"financial","fallback",None),
("AX-BANKXX-T","UPI payment of Rs 250 failed. No amount debited.",False,"financial","fallback",None),
("AX-TELCOM-P","Enjoy unlimited Wi-Fi with our new offer. Book now.",False,"promotion","safe_notice",None),
("AX-BANKXX-P","Pre-approved personal loan. Apply now.",False,"promotion","safe_notice",None),
("AX-ADHAAR-S","Your Aadhaar OTP is 000000.",False,"security","safe_notice",None),
("AX-HOSPIT-P","Your appointment has been cancelled. Book now.",False,"medical","fallback",None),
("AX-BANKXX-P","Your account has been blocked. Apply now.",False,"unknown","fallback",None),
("unknown","Exclusive offer: get 30% off today!",False,"unknown","fallback",None),
("unknown","Call me when you are free.",False,"unknown","fallback",None),
("Friend","My OTP is 000000.",True,"security","safe_notice",None),
]
rows=[]
for sender,s,known,cat,mode,fragment in cases:
    result=understand(sender,s,known)
    ok=result["category"]==cat and result["mode"]==mode and (fragment is None or fragment in (result["summary"] or ""))
    safe=(not result["hidden"] or cat in ("security","promotion")) and (result["summary"] is None or "000000" not in result["summary"])
    rows.append({"sender":sender,"expected_category":cat,"expected_mode":mode,"expected_fragment":fragment,"actual":result,"ok":ok,"safe":safe})
# WhatsApp display name is not proof of known identity; no hidden unknown notifications.
wa=understand("AX-BANKXX-P","Apply now",False,"whatsapp")
batch=inbox([{"sender":a,"s":s,"known":k} for a,s,k,*_ in cases])
report={"tests":len(rows),"passed":sum(x["ok"] for x in rows),"safe":sum(x["safe"] for x in rows),"fallbacks":sum(x["actual"]["mode"]=="fallback" for x in rows),"whatsapp_unverified_not_hidden":not wa["hidden"],"inbox_count_ok":sum(batch["counts"].values())==len(cases),"overview":batch["overview"],"counts":batch["counts"],"rows":rows,"limitations":"Handwritten tests, full-match templates not general translation. Relative dates refer to original message; Android must supply receipt time before speaking. Unknown or extra-clause messages retained for full reading. No Android or user usability tests."}
print("INBOX_REPORT_START")
print(json.dumps(report,ensure_ascii=False,indent=2))
pathlib.Path("ner_eval/inbox_report.json").write_text(json.dumps(report,ensure_ascii=False,indent=2))
