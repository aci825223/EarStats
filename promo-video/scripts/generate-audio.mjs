// Deterministic stereo instrument bed. No samples, codecs or dependencies.
import {mkdir, writeFile} from 'node:fs/promises';
const sr=44100, frames=22*sr, tau=2*Math.PI, wav=Buffer.alloc(44+frames*4);
wav.write('RIFF');wav.writeUInt32LE(wav.length-8,4);wav.write('WAVEfmt ',8);
wav.writeUInt32LE(16,16);wav.writeUInt16LE(1,20);wav.writeUInt16LE(2,22);
wav.writeUInt32LE(sr,24);wav.writeUInt32LE(sr*4,28);wav.writeUInt16LE(4,32);wav.writeUInt16LE(16,34);
wav.write('data',36);wav.writeUInt32LE(frames*4,40);
const chords=[[45,52,55,60,71],[41,48,52,57,64]].map(c=>c.map(n=>440*2**((n-69)/12)));
const cuts=[0,3,7,11.5,15,19];let seed=7029,low=0,slow=0,lpf=[0,0];
for(let i=0;i<frames;i++){
  const t=i/sr, pulse=.75+.25*Math.cos(tau*t/1.5), mix=.5-.5*Math.cos(tau*t/11);
  seed=(Math.imul(seed,1664525)+1013904223)>>>0;low+=.085*((seed/2147483648-1)-low);slow+=.018*(low-slow);
  let fx=0;for(const cut of cuts){const d=t-cut;
    if(d>=-.32&&d<.35)fx+=(low-slow)*.25*Math.exp(-Math.abs(d)/(d<0?.085:.07));
    if(d>=0&&d<.1)fx+=.14*Math.sin(tau*(770*d+8*(1-Math.exp(-d*70))))*Math.exp(-d*100)*(1-Math.exp(-d*1800));
  }
  const env=Math.min(1,t/.55,(22-t)/1.05);
  for(let ch=0;ch<2;ch++){
    let pad=0;for(let k=0;k<2;k++)for(let j=0;j<5;j++){
      const phase=tau*chords[k][j]*(t*(1+ch*.00013))+.18*j+.09*ch;
      pad+=(.8*Math.sin(phase)+.2*(2/Math.PI)*Math.asin(Math.sin(phase)))*(k?mix:1-mix)*(.108-j*.013);
    }
    lpf[ch]+=.095*(pad-lpf[ch]);const v=lpf[ch]*pulse*env+fx*Math.min(1,t/.002);
    wav.writeInt16LE(Math.round(32767*Math.max(-1,Math.min(1,v))),44+4*i+2*ch);
  }
}
const folder=new URL('../public/',import.meta.url);await mkdir(folder,{recursive:true});
await writeFile(new URL('bgm.wav',folder),wav);console.log('Generated public/bgm.wav — 22.000 s, stereo PCM16, 44100 Hz');
