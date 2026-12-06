"""Evaluate the original external banking model. No user data or credentials."""
import json, hashlib, time, pathlib, re
import numpy as np
import onnxruntime as ort
from tokenizers import BertWordPieceTokenizer

labels=["O","B-TRANSACTION_AMOUNT","I-TRANSACTION_AMOUNT","B-BALANCE_AMOUNT","I-BALANCE_AMOUNT","B-MERCHANT","I-MERCHANT","B-MERCHANT_VPA","I-MERCHANT_VPA","B-ACCOUNT","I-ACCOUNT","B-CARD","I-CARD","B-REFERENCE_ID","I-REFERENCE_ID","B-BANK_NAME","I-BANK_NAME","B-TRANSACTION_DATE","I-TRANSACTION_DATE"]
# Handwritten, anonymized SMS-style challenge set. Not a statistically representative held-out corpus.
cases=[
("debit","Rs.140.00 debited from HDFC Bank A/c XX1234 to SWIGGY on 05-Dec-26. Avl Bal Rs.6,120.00.",["140.00"],["6,120.00"]),
("credit","INR 2,500.00 credited to your SBI account XX4321 via IMPS from RAVI. Available balance INR 19,500.00.",["2,500.00"],["19,500.00"]),
("card","Your ICICI Bank Credit Card ending 1234 was used for INR 1450 at AMAZON on 05-Dec-2026.",["1450"],[]),
("upi","Paid Rs. 59.50 from A/c XX1234 to merchant@upi via UPI. Ref 123456789012.",["59.50"],[]),
("refund","Refund of INR 399 has been credited to your account.",["399"],[]),
("reversal","Rs. 250 debited earlier has been reversed to your account XX1234.",["250"],[]),
("debit","INR 1,25,000.00 debited. Available balance INR 2,50,000.00.",["1,25,000.00"],["2,50,000.00"]),
("balance","Your available balance in A/c XX1234 is Rs.35000.00.",[],["35000.00"]),
("debit","Rs 140 sent from your HDFC Bank account to a UPI beneficiary.",["140"],[]),
("credit","Your pension of Rs 3000 credited to your bank account.",["3000"],[]),
("debit","INR 100 spent on card XX1234 at METRO. Available limit INR 50000.",["100"],["50000"]),
("credit","Rs. 12,000 credited to A/c XX1234. Bal Rs. 23,000.",["12,000"],["23,000"]),
("failed","UPI payment of Rs 250 failed. No amount debited.",None,None),
("pending","Payment of Rs 500 is pending. Please wait.",None,None),
("bill","Your EMI of Rs 4500 is due on December 15.",None,None),
("promotion","Get Rs.500 cashback on your next transaction. Apply now.",None,None),
("personal","Amma, please send me 500 rupees tomorrow.",None,None),
("otp","Use verification code 000000 to sign in.",None,None),
]
p=pathlib.Path("ner_eval/model.onnx")
digest=hashlib.sha256(p.read_bytes()).hexdigest()
assert digest=="16fe002a4033e2fec8d1e8999a96e8ad8a221e1f47d96f7f5d1f20c3d66e6525",digest
tok=BertWordPieceTokenizer("ner_eval/vocab.txt",lowercase=True)
tok.enable_truncation(max_length=128)
opts=ort.SessionOptions(); opts.intra_op_num_threads=2
session=ort.InferenceSession(str(p),sess_options=opts,providers=["CPUExecutionProvider"])
inputs=[i.name for i in session.get_inputs()]
def extract(message):
 e=tok.encode(message)
 values={"input_ids":e.ids,"attention_mask":e.attention_mask,"token_type_ids":e.type_ids}
 feed={name:np.array([values[name]],dtype=np.int64) for name in inputs}
 t=time.perf_counter()
 logits=session.run(None,feed)[0]
 elapsed=(time.perf_counter()-t)*1000
 assert logits.ndim==3 and logits.shape[-1]==len(labels),logits.shape
 ids=np.argmax(logits[0],axis=-1)
 spans=[]; current=None
 for idx,(start,end) in zip(ids,e.offsets):
  if start==end: continue
  tag=labels[int(idx)]
  if tag=="O":
   if current: spans.append(current);current=None
   continue
  prefix,kind=tag.split("-",1)
  if current and prefix=="I" and current[0]==kind:
   current=(kind,current[1],end)
  else:
   if current: spans.append(current)
   current=(kind,start,end)
 if current:spans.append(current)
 entities={}
 for kind,a,b in spans: entities.setdefault(kind,[]).append(message[a:b])
 return entities,round(elapsed,2)
def norm(s):
 s=re.sub(r"[^0-9.]","",s)
 try:return str(__import__("decimal").Decimal(s).normalize())
 except:return s
if __name__=="__main__":
    rows=[]
    for category,msg,amt,bal in cases:
     entities,ms=extract(msg)
     row={"category":category,"message":msg,"entities":entities,"ms":ms}
     for key,expected in [("TRANSACTION_AMOUNT",amt),("BALANCE_AMOUNT",bal)]:
      if expected is not None: row[key+"_exact"]=sorted(map(norm,entities.get(key,[])))==sorted(map(norm,expected))
     rows.append(row)
    metrics={k:{"correct":sum(r.get(k)==True for r in rows),"tested":sum(k in r for r in rows)} for k in ["TRANSACTION_AMOUNT_exact","BALANCE_AMOUNT_exact"]}
    report={"source":"original v1.0.0 INT8 ONNX","sha256":digest,"inputs":inputs,"metrics":metrics,"rows":rows,"limitations":"Small handwritten challenge set, CPU runner timing, base tokenizer from original training model; diagnostic non-transaction cases not included in exact-match metrics."}
    print(json.dumps(report,ensure_ascii=False,indent=2))
    pathlib.Path("ner_eval/report.json").write_text(json.dumps(report,ensure_ascii=False,indent=2))
    