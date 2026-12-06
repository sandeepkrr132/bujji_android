"""Experimental routing + translation with abstention. No real user data."""
import re,json,pathlib,time
from collections import Counter
from evaluate_indictrans import translate,normalize,cases as baseline
from evaluate_hybrid import process as bank,security,promo,finance,valid_money

header=re.compile(r"[A-Z]{2}-[A-Z0-9]{3,12}(?:-([PSTG]))?",re.I)
urgent=re.compile(r"\b(cancelled|canceled|rescheduled|failed|due|credited|debited|blocked|fraud|urgent|emergency|disconnected|suspended)\b",re.I)
advert=re.compile(r"\b(offer|discount|cashback|apply today|apply now|unlimited wi-fi|joining fee|book now)\b",re.I)
mixed=re.compile(r"\b(ayinka|ayinaka|nenu|vastanu|vastunna|vellava|cheppu|chey|chesta|chestha|ippudu|tarvata|taruvata|kadha|ledu|raanu|anna|ki|ga)\b",re.I)
negative=re.compile(r"\b(?:not|no|never|cannot|can't|don't|won't|haven't|hasn't|isn't|wasn't|cancelled|canceled|failed|declined)\b",re.I)
te_negative=re.compile(r"లేదు|లేదని|లేను|లేరు|రాను|రాలే|కాదు|కాలేదు|వద్దు|వద్దని|కండి|కూడదు|విఫల|రద్దు|బడలేదు|చేయలేదు|తీసుకోక")
def normalize_mixed(s):
    # Only bounded expressions where the meaning is unambiguous.
    rules=[
    (r"(?:Okay\s+)?free ayin(?:ka|aka) call me(?: anna)?[.!]?", "Call me when you are free."),
    (r"Amma,?\s+nenu late ga vastanu[.!]?", "Mom, I will come late."),
    (r"Nanna hospital ki vellava\?", "Dad, did you go to the hospital?"),
    ]
    for p,t in rules:
        if re.fullmatch(p,s,re.I):return t
    return None
def clean(s):
    s=normalize(s)
    # Repair a missing boundary between a request and a commitment, without changing actors.
    s=re.sub(r"\b(?:please )?drop me (?:a )?message\s+(?=I['’]ll\b|I will\b)","Please send me a message. ",s,flags=re.I)
    s=re.sub(r"\b(?:pick you up at|pick you up from)\b","come to pick you up at",s,flags=re.I)
    # Remove grouping separators before inference only for valid currency amounts.
    s=re.sub(r"(?i)(\b(?:rs\.?|inr)\s*|₹\s*)(\d+(?:,\d+)+(?:\.\d+)?)",lambda m:m[1]+m[2].replace(",","") if valid_money.fullmatch(m[2]) else m[0],s)
    return s
def numbers(s):
    # Only normalize grouping commas and optional spaces; do not merge dates or times.
    s=re.sub(r"(?<=\d),\s*(?=\d{3}(?:\D|$))","",s)
    return sorted(re.findall(r"\d+(?:[.:/-]\d+)*",s))
def validated(s,t,eos):
    if not eos or not re.search(r"[\u0c00-\u0c7f]",t):return "invalid_output"
    if numbers(s)!=numbers(t):return "numeric_mismatch"
    if negative.search(s) and not te_negative.search(t):return "negation_not_verified"
    # Reject untranslated relative-day terms in the output and missing day markers.
    for pat,te in [(r"\btomorrow\b","రేప"),(r"\btoday\b","ఈ రోజు|ఈరోజు|నేడు"),(r"\byesterday\b","నిన్న")]:
        if re.search(pat,s,re.I) and not re.search(te,t):return "day_not_verified"
    if re.search(r"\bAM\b",s,re.I) and not re.search(r"ఉదయం|అర్ధరాత్రి|\bAM\b",t,re.I):return "am_not_verified"
    if re.search(r"\bPM\b",s,re.I) and not re.search(r"మధ్యాహ్నం|సాయంత్రం|రాత్రి|\bPM\b",t,re.I):return "pm_not_verified"
    return None
def process(sender,s,known=False):
    def out(category,mode,text=None,reason=None):
        return dict(category=category,mode=mode,text=text,reason=reason)
    if security.search(s):return out("security","protected","రహస్య కోడ్ ఉన్న సందేశం. చదవడం లేదు.")
    h=header.fullmatch(sender)
    if not known and h and h[1]=="P" and advert.search(s) and not urgent.search(s):return out("promotion","hidden")
    category="personal" if known else "other"
    if not known and h:
        if re.search(r"\b(hospital|clinic|doctor|appointment|medical|dose|lab report)\b",s,re.I):category="medical"
        elif re.search(r"\b(bill|emi|late fee)\b",s,re.I):category="bill"
        elif finance.search(s):category="financial"
        elif h[1]=="G":category="government"
        elif h[1]=="S":category="service"
        elif h[1]=="T":category="transactional"
    if re.search(r"[\u0c00-\u0c7f]",s) and not re.search(r"[A-Za-z]",s):return out(category,"original_telugu",s)
    if category=="financial":
        f=bank(sender,s)
        # Emit the banking summary only for a full-match, source-bound simple debit/credit
        # with balance. Otherwise retain every clause via guarded translation.
        pattern=r"(?:Rs\.?|INR|₹)\s*\d[\d,]*(?:\.\d{1,2})?\s+(?:debited|credited)(?:\s+(?:from|to) your (?:bank )?account)?[.!]?\s*(?:(?:Available balance|Balance|Avl Bal)\s*(?:Rs\.?|INR|₹)\s*\d[\d,]*(?:\.\d{1,2})?[.!]?)?"
        if re.fullmatch(pattern,s,re.I) and f["kind"] in ("debit","credit") and f["summary"] and f["amount"] is not None:
            # Compare numeric values after removing Indian grouping; never speak a truncated amount.
            a=re.sub(r"(?<=\d),(?=\d)","",s)
            if numbers(a)==numbers(f["summary"]):return out(category,"bank_hybrid",f["summary"])
    if mixed.search(s):
        n=normalize_mixed(s)
        if n is None:return out(category,"fallback",reason="unresolved_code_mix")
    else:n=s
    n=clean(n)
    # Split on terminal punctuation only, not decimal points, initials or dates.
    # Keep question marks and directives; each clause must independently pass guards.
    parts=re.split(r"(?<=[!?])\s+|(?<!\bDr)(?<!\bRs)(?<!\bMr)(?<=\.)\s+(?=[A-Z])",n)
    translated=[]
    for part in parts:
        if not part.strip():continue
        try:t,eos=translate(part)
        except Exception as e:return out(category,"fallback",reason=type(e).__name__)
        why=validated(part,t,eos)
        if why:return out(category,"fallback",reason=why)
        translated.append(t)
    return out(category,"translation"," ".join(translated))
# Regression set includes earlier failures; add new adversarial cases.
rows=[]
sender_map={"personal":"Contact","medical":"AX-HOSPIT-S","financial":"AX-BANKXX-T","bill":"AX-POWERB-S","service":"AX-TELCOM-S","government":"AX-GOVTXX-G","promotion":"AX-TELCOM-P"}
data=[(sender_map[k],s,k=="personal") for k,s in baseline]+[
("Contact","Don't call me before 7 PM. I'll call you tomorrow.",True),
("Contact","I will not send you 500 rupees today.",True),
("Contact","Nenu ippudu busy ga unna. Later call chestha.",True),
("AX-BANKXX-S","Rs 1,25,000 debited. Balance Rs 2,50,000.",False),
("AX-BANKXX-T","Your payment of Rs 250 was not successful.",False),
("AX-BANKXX-P","Your account is blocked. Apply now.",False),
("AX-GOVTXX-G","Your verification code is 000000.",False),
("Contact","Your OTP is 000000.",True),
("AX-HOSPIT-S","Your appointment is cancelled. Do not visit.",False),
("AX-TELCOM-S","Your plan will expire tomorrow.",False),
("AX-POWERB-S","Pay Rs 2450 by 12 December. If already paid, ignore.",False),
("Contact","రేపు ఇంటికి వస్తాను.",True),
("AX-FOOBAZ-P","Exclusive offer! Get 30% off.",False),
("Contact","I got a job offer today.",True),
("AX-BANKXX-T","Rs 999.50 credited to your account.",False),
("AX-FOOBAZ-S","Your service request is pending.",False),
]
for idx,(sender,s,known) in enumerate(data,1):
    t=time.perf_counter();result=process(sender,s,known)
    row=dict(id=idx,sender=sender,input=s,**result,ms=round((time.perf_counter()-t)*1000,2))
    rows.append(row)
    print("HYBRID_TRANSLATION_CASE "+json.dumps(row,ensure_ascii=False),flush=True)
report=dict(tested=len(rows),modes=dict(Counter(r["mode"] for r in rows)),fallback_reasons=dict(Counter(r["reason"] for r in rows if r["mode"]=="fallback")),unsafe_hidden=sum(r["mode"]=="hidden" and (urgent.search(r["input"]) or r["sender"]=="Contact") for r in rows),rows=rows,limitations="Regression and handwritten challenges, not independent real-world accuracy. Guards do not prove semantic fidelity, especially actor roles, temporal relations or medical instructions. CPU only; no APK integration.")
pathlib.Path("translation-hybrid-report.json").write_text(json.dumps(report,ensure_ascii=False,indent=2))
print("HYBRID_TRANSLATION_METRICS "+json.dumps({k:v for k,v in report.items() if k!="rows"},ensure_ascii=False),flush=True)
