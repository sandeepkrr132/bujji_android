"""Offline inference challenge, synthetic/anonymized cases; not a trained or scored model."""
import json, os, re, time, pathlib, statistics, sys
from collections import Counter
import numpy as np
from huggingface_hub import snapshot_download
from tokenizers import Tokenizer
from IndicTransToolkit import IndicProcessor
import onnxruntime as ort

repo="hari31416/indictrans2-en-indic-dist-200M-ONNX-int8"
revision="1eaa43a3fb76f382f1b22c76e56f6ab4926ad68b"
snap=pathlib.Path(snapshot_download(repo_id=repo, revision=revision, allow_patterns=["*.onnx","*.onnx.data","tokenizer_src.json","tokenizer_tgt.json","tokenizer_meta.json","generation_config.json"]))
size=sum(x.stat().st_size for x in snap.iterdir() if x.is_file())
ip=IndicProcessor(inference=True)
src=Tokenizer.from_file(str(snap/"tokenizer_src.json"))
tgt=Tokenizer.from_file(str(snap/"tokenizer_tgt.json"))
meta=json.loads((snap/"tokenizer_meta.json").read_text())
gen=json.loads((snap/"generation_config.json").read_text())
opts=ort.SessionOptions()
opts.intra_op_num_threads=2
opts.inter_op_num_threads=1
enc,dec,past=[ort.InferenceSession(str(snap/f),sess_options=opts,providers=["CPUExecutionProvider"]) for f in ["encoder_model.onnx","decoder_model.onnx","decoder_with_past_model.onnx"]]
layers=(len(dec.get_outputs())-1)//4
def translate(text):
    if hasattr(ip,"_placeholder_entity_maps"): ip._placeholder_entity_maps.queue.clear()
    s=src.encode(ip.preprocess_batch([text],src_lang="eng_Latn",tgt_lang="tel_Telu")[0])
    ids=np.array([[i if i<meta["src_dict_size"] else meta["unk_id"] for i in s.ids]],dtype=np.int64)
    mask=np.array([s.attention_mask],dtype=np.int64)
    hidden=enc.run(["last_hidden_state"],{"input_ids":ids,"attention_mask":mask})[0]
    start=int(gen.get("decoder_start_token_id",2));eos=int(gen.get("eos_token_id",2))
    seq=[start];previous=None
    for step in range(128):
        token=np.array([[seq[-1]]],dtype=np.int64)
        if step==0:
            out=dec.run(None,{"input_ids":token,"encoder_hidden_states":hidden,"encoder_attention_mask":mask})
        else:
            feed={"input_ids":token,"encoder_attention_mask":mask}
            for i in range(layers):
                for j,k in enumerate(["decoder.key","decoder.value","encoder.key","encoder.value"]):
                    feed[f"past_key_values.{i}.{k}"]=previous[i*4+j]
            out=past.run(None,feed)
        previous=out[1:]
        seq.append(int(np.argmax(out[0][0,-1,:])))
        if seq[-1]==eos:break
    raw=tgt.decode([i if i<meta["tgt_dict_size"] else meta["unk_id"] for i in seq],skip_special_tokens=True)
    return ip.postprocess_batch([raw],lang="tel_Telu")[0],seq[-1]==eos
def normalize(s):
    s=s.replace("’","'")
    # Do not rewrite names, dates, or financial amounts.
    s=re.sub(r"\b(\d+)\s*mins?\b",lambda m:m[1]+" minutes",s,flags=re.I)
    s=re.sub(r"\bu\b","you",s,flags=re.I)
    s=re.sub(r"\bur\b","your",s,flags=re.I)
    s=re.sub(r"\bpls\b","please",s,flags=re.I)
    s=re.sub(r"\btmrw\b","tomorrow",s,flags=re.I)
    s=re.sub(r"\bmsg\b","message",s,flags=re.I)
    s=re.sub(r"\b(\d+) minutes i will call you\b",r"I will call you in \1 minutes",s,flags=re.I)
    return s
cases=[
("personal","2 min i will call u"),
("personal","Sorry can't talk now, in a meeting. Please drop me message I'll call you back"),
("personal","Can't talk now. Text me."),
("personal","I'll call you back."),
("personal","Can you call back later?"),
("personal","Okay free ayinka call me anna"),
("personal","I will come home tomorrow at 6 PM."),
("personal","I will not come home tomorrow at 6 PM."),
("personal","Please bring medicines for dad."),
("personal","I got a job offer today!"),
("personal","Don't wait for me. Have dinner."),
("personal","Pls call me after 10 min."),
("personal","I'm at work. I'll message u tmrw."),
("personal","Please send 500 rupees tomorrow."),
("personal","I haven't received the money yet."),
("personal","Amma, nenu late ga vastanu."),
("personal","Nanna hospital ki vellava?"),
("personal","Don't call now, call after 8 PM."),
("personal","I'll pick you up at the station at 7 AM."),
("personal","I cannot come today but I can come tomorrow."),
("medical","Your appointment at the hospital is tomorrow at 10:30 AM."),
("medical","Your appointment on Monday at 9 AM has been cancelled. Do not visit the clinic."),
("medical","Your appointment has been rescheduled from Monday to Tuesday at 4 PM."),
("medical","Please arrive 15 minutes early and bring your previous reports."),
("medical","Your lab report is ready. Collect it after 3 PM."),
("medical","Do not take the next dose until you speak to your doctor."),
("medical","Your consultation with Dr Rao is at City Hospital on 12 December at 11 AM."),
("medical","Your appointment is not confirmed. Please call the clinic."),
("financial","Rs 140 debited from your HDFC Bank account."),
("financial","INR 2,500 credited to your SBI account. Available balance INR 19,500."),
("financial","Your UPI payment of Rs 250 failed. No amount was debited."),
("financial","Payment of Rs 600 is pending. Please wait."),
("financial","Refund of INR 399 has been credited to your account."),
("financial","Rs 32,000 debited. Available balance Rs 2,50,000."),
("financial","Your pension of Rs 3000 has been credited."),
("financial","If you did not make this transaction, contact your bank."),
("bill","Your electricity bill of Rs 2450 is due on December 15."),
("bill","Your EMI of Rs 4500 is due on 07-Dec-2026."),
("bill","Pay before December 10 to avoid a late fee of Rs 100."),
("bill","If you have already paid, ignore this message."),
("service","Your internet plan has been successfully changed effective 07-Dec-2026."),
("service","Your service ticket is closed. To reopen it, contact support."),
("service","Your parcel will be delivered tomorrow."),
("service","Water supply will be interrupted from 10 AM to 2 PM."),
("service","Your train is delayed by 45 minutes."),
("government","Your income tax return has been processed."),
("government","Your application has not been approved yet."),
("promotion","Enjoy unlimited Wi-Fi with our new broadband offer."),
("promotion","Pre-approved loan of Rs 500000. Apply today."),
("promotion","Get Rs 500 cashback on your next transaction.")
]
def digits(s):
    return sorted(re.findall(r"\d+(?:[,.:\-/]\d+)*",s))
if __name__=="__main__":
    rows=[]
    for i,(cat,s) in enumerate(cases,1):
        n=normalize(s)
        outputs={}
        for mode,txt in [("raw",s),("normalized",n)]:
            if mode=="normalized" and n==s:
                outputs[mode]={**outputs["raw"],"reused":True}
                continue
            t=time.perf_counter()
            try:
                out,eos=translate(txt)
                outputs[mode]={"text":out,"ms":round((time.perf_counter()-t)*1000,2),"eos":eos,"telugu_script":bool(re.search(r"[\u0c00-\u0c7f]",out)),"digit_strings_exact":digits(txt)==digits(out)}
            except Exception as e:
                outputs[mode]={"error":str(e)[:300]}
        row={"id":i,"category":cat,"input":s,"normalized":n,"outputs":outputs}
        rows.append(row)
        print("TRANSLATION_CASE "+json.dumps(row,ensure_ascii=False),flush=True)
    metrics={}
    for mode in ["raw","normalized"]:
        results=[r["outputs"][mode] for r in rows]
        numeric=[r["outputs"][mode] for r in rows if digits(r["input"])]
        timings=[x["ms"] for x in results if "ms" in x and not x.get("reused")]
        metrics[mode]={"completed":sum("text" in x for x in results),"telugu_script":sum(x.get("telugu_script",False) for x in results),"finished_eos":sum(x.get("eos",False) for x in results),"literal_digit_match":sum(x.get("digit_strings_exact",False) for x in numeric),"numeric_cases":len(numeric),"median_ms":statistics.median(timings) if timings else None}
    report={"repo":repo,"revision":revision,"bytes":size,"cases":len(rows),"metrics":metrics,"rows":rows,"limitations":"Literal digit matching is not semantic accuracy; Telugu number words may be correct. All cases are anonymized examples or handwritten challenges. CPU runner, not Android. Translation, not summarization. Requires human review of direction, negation, dates and complete meaning."}
    pathlib.Path("indictrans-report.json").write_text(json.dumps(report,ensure_ascii=False,indent=2))
    print("TRANSLATION_METRICS "+json.dumps({k:v for k,v in report.items() if k!="rows"},ensure_ascii=False),flush=True)
    