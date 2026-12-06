"""Experimental hybrid banking SMS evaluator. Never acts on messages."""
import re, json, base64, pathlib, math
import numpy as np
from decimal import Decimal
import evaluate_bank_ner as ner

m=json.loads(pathlib.Path("tests/fixtures/financial_fasttext.json").read_text())
emb=m["embMin"]+np.frombuffer(base64.b64decode(m["embeddingsBase64"]),dtype=np.uint8).reshape(m["numBuckets"],m["embeddingDim"]).astype(float)/255*(m["embMax"]-m["embMin"])
weights=np.array(m["outputWeights"]); bias=np.array(m["outputBias"])
def hash_word(s):
    h=2166136261
    for c in s: h=((h^ord(c))*16777619)&0xffffffff
    return h%m["numBuckets"]
def fasttext(text):
    indices=[]
    for word in re.sub(r"[^a-z0-9\s]"," ",text.lower()).split():
        if len(word)<2: continue
        indices.append(hash_word(word))
        b="<"+word+">"
        for n in range(m["minNgram"],m["maxNgram"]+1):
            indices.extend(hash_word(b[i:i+n]) for i in range(len(b)-n+1))
    logits=weights@emb[indices or [0]].mean(axis=0)+bias
    p=np.exp(logits-logits.max());p/=p.sum()
    i=int(p.argmax())
    return m["labels"][i],round(float(p[i]),4)

# Currency spans must originate in the source. Account numbers and OTPs are not currency.
# Capture the entire numeric token before validating it. A sentence-ending
# period is not a decimal separator; malformed amounts must not become prefixes.
money=re.compile(r"(?i)(?:\b(?:rs\.?|inr)\s*|₹\s*)(\d+(?:,\d+)*(?:\.\d+)?)(?!\d|,\d|\.\d)")
currency_prefix=re.compile(r"(?i)(?:\b(?:rs\.?|inr)\s*|₹\s*)(?=\d)")
valid_money=re.compile(r"(?:\d+|\d{1,3}(?:,\d{3})+|\d{1,2}(?:,\d{2})*,\d{3})(?:\.\d{1,2})?")
balance_marker=re.compile(r"(?i)\b(?:(?:available\s+)?(?:account\s+)?balance|avl\.?\s*bal(?:ance)?|bal)(?:\s+in\s+(?:a/c|account)\s+\S+)?\s*(?:is|:|=)?\s*$")
limit_marker=re.compile(r"(?i)\b(?:available|remaining|credit)\s+limit\s*(?:is|:|=)?\s*$")
security=re.compile(r"(?i)\b(?:otp|one[ -]time\s+(?:password|code)|(?:verification|authentication|security|login)\s+code|passcode|password|cvv)\b|ఓటీపీ")
promo=re.compile(r"(?i)\b(?:apply (?:now|today)|pre.approved|exclusive offer|avail (?:now|today)|book now|shop today|cashback on your next|save big|% off|free ott)\b")
finance=re.compile(r"(?i)\b(?:bank|account|a/c|acct|upi|imps|neft|rtgs|card|refund|pension|balance|emi|payment|transaction)\b")
failure=re.compile(r"(?i)\b(?:fail(?:ed|ure)?|declined|unsuccessful|not successful|not debited|no amount debited|not credited|no amount credited)\b")
pending=re.compile(r"(?i)\b(?:pending|processing|in progress|will be (?:debited|credited|settled|refunded)|scheduled)\b")
due=re.compile(r"(?i)\b(?:due|pay before|pay by|outstanding|overdue)\b")
refund=re.compile(r"(?i)\brefund(?:ed)?\b")
reversal=re.compile(r"(?i)\b(?:reversed|reversal)\b")
credit=re.compile(r"(?i)\b(?:credited|received|deposited)\b")
debit=re.compile(r"(?i)\b(?:debited|spent|paid|sent|deducted|withdrawn|used for)\b")
def val(s):
    return Decimal(s.replace(",",""))
def source_amount(s):
    return str(val(s))
def process(sender,text,known=False):
    # Priority gates protect private and personal messages even from high-confidence ML errors.
    ft,conf=fasttext(text)
    result={"kind":"unknown","amount":None,"balance":None,"limit":None,"fasttext":ft,"confidence":conf,"text":text,"summary":None,"ner_amount":None}
    if security.search(text):
        result.update(kind="otp",text=None,summary="రహస్య కోడ్ ఉన్న సందేశం. చదవడం లేదు.")
        return result
    if known:
        result.update(kind="personal")
        return result
    header=re.fullmatch(r"[A-Z]{2}-[A-Z0-9]{3,12}-([PSTG])",sender.upper())
    suffix=header.group(1) if header else None
    # Header category is a signal, not proof of authenticity.
    if suffix=="P" or (promo.search(text) and ft=="PROMOTIONAL_SPAM" and conf>=.85 and header):
        result.update(kind="promotion",summary="ప్రకటన సందేశం.")
        return result
    if not header or not finance.search(text):
        return result
    spans=list(money.finditer(text))
    if len(spans)!=len(list(currency_prefix.finditer(text))) or any(not valid_money.fullmatch(a.group(1)) for a in spans):
        result["kind"]="ambiguous"
        return result
    amounts=[]; balances=[]; limits=[]
    for a in spans:
        prefix=text[max(0,a.start()-85):a.start()]
        if balance_marker.search(prefix): balances.append(a.group(1))
        elif limit_marker.search(prefix): limits.append(a.group(1))
        else: amounts.append(a.group(1))
    if len(balances)>1 or len(limits)>1:
        result["kind"]="ambiguous"
        return result
    if len(balances)==1: result["balance"]=source_amount(balances[0])
    if len(limits)==1: result["limit"]=source_amount(limits[0])
    # NER is supporting evidence, never a transaction-status detector.
    entities,_=ner.extract(text)
    candidates=entities.get("TRANSACTION_AMOUNT",[])
    try:
        nvals=[source_amount(x.strip()) for x in candidates if re.fullmatch(r"[\d,]+(?:\.\d+)?",x.strip())]
    except Exception: nvals=[]
    if len(nvals)==1:result["ner_amount"]=nvals[0]
    # Abstain on multiple unexplained amounts; do not choose a balance as the transaction.
    if len(amounts)==1:
        amount=source_amount(amounts[0])
        if nvals and (len(nvals)!=1 or val(nvals[0])!=val(amount)):
            result["kind"]="ambiguous"
            return result
        result["amount"]=amount
    elif len(amounts)>1:
        result["kind"]="ambiguous"
        return result
    # Negative/conditional status takes precedence over money direction.
    if re.search(r"(?i)\b(?:if|whether|might|may|could|should|would|expected|requested|not paid|not spent|not sent|not deducted|not withdrawn)\b",text): kind="ambiguous"
    elif failure.search(text): kind="failed"
    elif pending.search(text): kind="pending"
    elif due.search(text): kind="bill"
    elif reversal.search(text) and not re.search(r"(?i)\b(?:will|expected|request)\b",text):kind="reversal"
    elif refund.search(text) and credit.search(text):kind="refund"
    elif refund.search(text):kind="ambiguous"
    elif credit.search(text) and debit.search(text):kind="ambiguous"
    elif credit.search(text):kind="credit"
    elif debit.search(text):kind="debit"
    elif result["balance"] is not None or result["limit"] is not None:kind="balance"
    else:kind="unknown"
    result["kind"]=kind
    if kind in ("unknown","ambiguous","bill") or (kind!="balance" and result["amount"] is None):return result
    a=result["amount"]
    status={
       "debit":f"{a} రూపాయల ఖర్చు జరిగినట్లు సందేశం వచ్చింది.",
       "credit":f"{a} రూపాయలు జమ అయినట్లు సందేశం వచ్చింది.",
       "refund":f"{a} రూపాయలు తిరిగి జమ అయినట్లు సందేశం వచ్చింది.",
       "reversal":f"{a} రూపాయల లావాదేవీ వెనక్కి మళ్లించినట్లు సందేశం వచ్చింది.",
       "failed":f"{a} రూపాయల లావాదేవీ విఫలమైనట్లు సందేశం వచ్చింది.",
       "pending":f"{a} రూపాయల లావాదేవీ ఇంకా పూర్తి కాలేదని సందేశం వచ్చింది.",
       "balance":"ఖాతా వివరాల సందేశం వచ్చింది."
    }[kind]
    if result["balance"] is not None: status+=f" సందేశంలోని బ్యాలెన్స్ {result['balance']} రూపాయలు."
    if result["limit"] is not None: status+=f" అందుబాటులో ఉన్న కార్డు పరిమితి {result['limit']} రూపాయలు."
    result["summary"]=status
    return result

# Fresh, manually authored challenge cases. Not a real-world representative test set.
# Expected: kind, amount, balance, limit; None means no asserted amount.
cases=[
("AX-HDFCBK-T","INR 1450 spent on your HDFC card at AMAZON. Available limit INR 25,000.",False,"debit","1450",None,"25000"),
("VM-SBIBNK-T","Rs. 8,500 credited to A/c XX1234. Avl Bal Rs. 32,000.",False,"credit","8500","32000",None),
("AD-ICICIB-T","Your ICICI Bank Credit Card ending 4321 was used for INR 899 at DMART.",False,"debit","899",None,None),
("AX-BANKXX-T","UPI payment of Rs 799 failed. No amount debited.",False,"failed","799",None,None),
("AX-BANKXX-T","Payment of Rs 600 is pending. Please wait.",False,"pending","600",None,None),
("AX-BANKXX-T","Refund of INR 349 credited to your account.",False,"refund","349",None,None),
("AX-BANKXX-T","Rs. 130 debited earlier has been reversed to your account.",False,"reversal","130",None,None),
("AX-BANKXX-S","Your available balance in A/c XX1234 is Rs. 16000.",False,"balance",None,"16000",None),
("AX-BANKXX-S","Your EMI of Rs 4500 is due on December 15.",False,"bill","4500",None,None),
("AX-TELCOM-P","Enjoy unlimited Wi-Fi. Book now.",False,"promotion",None,None,None),
("AX-BANKXX-P","Pre-approved loan of Rs 500000. Apply now.",False,"promotion",None,None,None),
("AX-BANKXX-T","Verification code 000000 to sign in.",False,"otp",None,None,None),
("Amma","I got a job offer today!",True,"personal",None,None,None),
("Daddy","Please send me 500 rupees tomorrow.",True,"personal",None,None,None),
("Amma","రేపు ఇంటికి వస్తాను.",True,"personal",None,None,None),
("unknown","I will call you when free.",False,"unknown",None,None,None),
("AX-TELCOM-S","Your internet plan has changed.",False,"unknown",None,None,None),
("AX-BANKXX-T","Rs 500 debited and Rs 100 credited to your account.",False,"ambiguous",None,None,None),
("AX-BANKXX-T","INR 1,25,000.00 debited. Available balance INR 2,50,000.00.",False,"debit","125000.00","250000.00",None),
("AX-BANKXX-S","Your account balance is Rs 0.00.",False,"balance",None,"0.00",None),
("AX-BANKXX-T","Rs 59.50 paid from A/c XX1234 to merchant@upi.",False,"debit","59.50",None,None),
("AX-BANKXX-S","Rs 200 will be credited to your bank account tomorrow.",False,"pending","200",None,None),
("AX-BANKXX-T","Rs 100 not credited to your account.",False,"failed","100",None,None),
("AX-BANKXX-T","Rs 450 debited from your bank account. Balance Rs 6000.",False,"debit","450","6000",None),
# Regression and edge cases after initial evaluation. Ambiguous predictions are safe fallbacks.
("AX-BANKXX-T","Rs 32,000 debited from your account.",False,"debit","32000",None,None),
("AX-BANKXX-T","INR 2,50,000.00 credited to your account.",False,"credit","250000.00",None,None),
("AX-BANKXX-S","Available balance: Rs 1,234,567.89.",False,"balance",None,"1234567.89",None),
("AX-BANKXX-S","Available balance: Rs 0.",False,"balance",None,"0",None),
("AX-BANKXX-T","Rs 12,34 debited from account.",False,"ambiguous",None,None,None),
("AX-BANKXX-T","Rs 120.567 debited from account.",False,"ambiguous",None,None,None),
("AX-BANKXX-T","Rs 500 debited from account. Balance Rs 1,2,3.",False,"ambiguous",None,None,None),
("AX-BANKXX-T","Rs 10.50 spent on card. Available limit Rs 99,999.50.",False,"debit","10.50",None,"99999.50"),
("AX-BANKXX-T","Rs 250 not paid from your account.",False,"ambiguous","250",None,None),
("AX-BANKXX-T","If Rs 500 credited to your account, contact us.",False,"ambiguous","500",None,None),
("AX-BANKXX-T","Refund of Rs 800 will be credited to your account.",False,"pending","800",None,None),
("AX-BANKXX-S","Balance Rs 500. Balance Rs 750.",False,"ambiguous",None,None,None),
("AX-BANKXX-T","Payment of Rs 250 failed. No amount debited.",False,"failed","250",None,None),
("Amma","Job offer confirmed, call me.",True,"personal",None,None,None),
("AX-BANKXX-T","Your login code is 000000.",False,"otp",None,None,None),

]
if __name__=="__main__":
    rows=[]
    for sender,msg,known,kind,amount,balance,limit in cases:
        r=process(sender,msg,known)
        expected=dict(kind=kind,amount=amount,balance=balance,limit=limit)
        r["expected"]=expected
        r["kind_ok"]=r["kind"]==kind
        r["fields_ok"]=all(r[k]==v for k,v in expected.items())
        r["unsafe_success"]=kind in ("failed","pending","bill","promotion","personal","otp","ambiguous","unknown") and r["kind"] in ("debit","credit","refund","reversal")
        rows.append(r)
    report={"regression_cases":24,"added_cases":len(rows)-24,"tested":len(rows),"kind_correct":sum(r["kind_ok"] for r in rows),"all_fields_correct":sum(r["fields_ok"] for r in rows),"unsafe_success":sum(r["unsafe_success"] for r in rows),"summaries":sum(r["summary"] is not None for r in rows),"rows":rows,"limitations":"Handwritten challenge cases; not independent real SMS data. No full personal-message or medical translation. Unknowns retained, not hidden. No mobile timing."}
    print("HYBRID_REPORT_START")
    print(json.dumps(report,ensure_ascii=False,indent=2))
    pathlib.Path("ner_eval/hybrid_report.json").write_text(json.dumps(report,ensure_ascii=False,indent=2))
    