import {interpolate, spring} from 'remotion';
export const t={bg:'#09090B', ink:'#F2F3F5', dim:'#ADB2BC', blue:'#4A9EFF',green:'#30D158',line:'rgba(255,255,255,.14)', font:'"PingFang SC", "Microsoft YaHei UI", "Noto Sans SC", system-ui, sans-serif',mono:'"SFMono-Regular", Consolas, "Liberation Mono", monospace',numbers:'tabular-nums' as const};
export const presets={settle:{damping:23,stiffness:145,mass:.8}, lens:{damping:18,stiffness:120,mass:.7}};
export const rise=(frame:number,delay=0)=>spring({frame:Math.max(0,frame-delay),fps:60,config:presets.settle});
export const ramp=(f:number,a:number,b:number)=>interpolate(f,[a,b],[0,1],{extrapolateLeft:'clamp',extrapolateRight:'clamp'});
