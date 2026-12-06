import json,pathlib,shutil,struct,hashlib,sys
from huggingface_hub import snapshot_download
from IndicTransToolkit import IndicProcessor
from indicnlp.transliterate.unicode_transliterate import UnicodeIndicTransliterator
from tokenizers import Tokenizer
repo="hari31416/indictrans2-en-indic-dist-200M-ONNX-int8"
revision="1eaa43a3fb76f382f1b22c76e56f6ab4926ad68b"
src=pathlib.Path(snapshot_download(repo_id=repo,revision=revision,allow_patterns=["*.onnx","*.onnx.data","tokenizer_src.json","tokenizer_tgt.json","tokenizer_meta.json","generation_config.json"]))
out=pathlib.Path("app/src/main/assets/indictrans");out.mkdir(parents=True,exist_ok=True)
for p in src.iterdir():
    if p.name.endswith((".onnx",".onnx.data")):shutil.copyfile(p,out/p.name)
a=json.loads((src/"tokenizer_src.json").read_text());b=json.loads((src/"tokenizer_tgt.json").read_text())
meta=json.loads((src/"tokenizer_meta.json").read_text());gen=json.loads((src/"generation_config.json").read_text())
assert a["model"]["type"]=="BPE",a["model"]["type"]
av=a["model"]["vocab"];bv=b["model"]["vocab"]
target=[""]*meta["tgt_dict_size"]
for k,v in bv.items():
    if v<len(target):target[v]=k
def writeint(f,n):f.write(struct.pack(">i",n))
def writes(f,s):
    raw=s.encode();writeint(f,len(raw));f.write(raw)
with (out/"bujji-tokenizer.bin").open("wb") as f:
    for n in [0x49543231,meta["src_dict_size"],meta["unk_id"],av["eng_Latn"],av["tel_Telu"],gen.get("eos_token_id",2),gen.get("decoder_start_token_id",2),len(av)]:writeint(f,n)
    for k,v in av.items():writes(f,k);writeint(f,v)
    merges=a["model"]["merges"];writeint(f,len(merges))
    for pair in merges:
        x,y=pair if isinstance(pair,list) else pair.split(" ",1)
        writes(f,x);writes(f,y)
    writeint(f,len(target))
    for v in target:writes(f,v)
    mapping={i:UnicodeIndicTransliterator.transliterate(chr(i),"hi","te") for i in range(0x900,0x980)}
    mapping={k:v for k,v in mapping.items() if v!=chr(k)}
    writeint(f,len(mapping))
    for k,v in mapping.items():writeint(f,k);writes(f,v)
with (out/"assets.properties").open("w") as f:
    for p in sorted(out.iterdir()):
        if p.name!="assets.properties":f.write(p.name+"="+str(p.stat().st_size)+":"+hashlib.sha256(p.read_bytes()).hexdigest()+"\n")
# Compare the actual model's Python tokenizer to the Java port on common messages.
ip=IndicProcessor(inference=True);tok=Tokenizer.from_file(str(src/"tokenizer_src.json"))
samples=["I will call you in 2 minutes.","Can't talk now.","Text me.","I am busy now.","I will call tomorrow.","Your appointment is tomorrow at 9 AM.","Please send me a message.","Don't wait for me.","I will not come home tomorrow at 6 PM.","Your parcel will be delivered tomorrow.","Please bring medicines for dad.","The train is delayed by 45 minutes."]
with pathlib.Path("indic-tokenizer-fixtures.tsv").open("w") as f:
    for s in samples:
        if hasattr(ip,"_placeholder_entity_maps"):ip._placeholder_entity_maps.queue.clear()
        prep=ip.preprocess_batch([s],src_lang="eng_Latn",tgt_lang="tel_Telu")[0]
        ids=[x if x<meta["src_dict_size"] else meta["unk_id"] for x in tok.encode(prep).ids]
        f.write(s+"\t"+",".join(map(str,ids))+"\t"+prep+"\n")
print("MODEL_BYTES",sum(p.stat().st_size for p in out.iterdir()))
print("TOKENIZER_CONFIG",json.dumps({k:a.get(k) for k in ["pre_tokenizer","decoder","post_processor"]})[:3500])
