import type { CSSProperties, ReactNode } from 'react';
import { AbsoluteFill } from 'remotion';
import { t } from '../theme';

const glass: CSSProperties = {
  boxSizing: 'border-box',
  background: 'rgba(20, 21, 27, 0.78)',
  backdropFilter: 'blur(22px)',
  border: '1px solid rgba(255, 255, 255, 0.13)',
  boxShadow: 'inset 0 1px 0 rgba(255, 255, 255, 0.18), 0 24px 60px rgba(0, 0, 0, 0.52)',
};

const PosterGrid = ({ width, height }: { width: number; height: number }) => (
  <AbsoluteFill style={{ background: '#09090B' }}>
    <svg width={width} height={height}>
      <defs>
        <pattern id="poster-grid" width="64" height="64" patternUnits="userSpaceOnUse">
          <path d="M 64 0 L 0 0 0 64" fill="none" stroke="#FFFFFF" strokeOpacity="0.055" strokeWidth="1" />
          <circle cx="0" cy="0" r="1.6" fill="#FFFFFF" fillOpacity="0.13" />
        </pattern>
      </defs>
      <rect width="100%" height="100%" fill="url(#poster-grid)" />
      {/* Subtle architectural registration crosshairs well clear of content */}
      <g stroke="#FFFFFF" strokeOpacity="0.18" strokeWidth="1.5">
        <path d="M 36 48 H 60 M 48 36 V 60" />
        <path d={`M ${width - 60} 48 H ${width - 36} M ${width - 48} 36 V 60`} />
        <path d={`M 36 ${height - 48} H 60 M 48 ${height - 60} V ${height - 36}`} />
        <path d={`M ${width - 60} ${height - 48} H ${width - 36} M ${width - 48} ${height - 60} V ${height - 36}`} />
      </g>
    </svg>
  </AbsoluteFill>
);

/** Faithful high-res vector of our redesigned Android adaptive icon (zero gradients). */
const AppIconBadge = ({ size = 112 }: { size?: number }) => (
  <div
    style={{
      width: size,
      height: size,
      borderRadius: size * 0.24,
      overflow: 'hidden',
      border: '1.5px solid rgba(255,255,255,0.18)',
      boxShadow: '0 18px 42px rgba(0,0,0,0.55), inset 0 1px 0 rgba(255,255,255,0.2)',
      flexShrink: 0,
    }}
  >
    <svg width={size} height={size} viewBox="0 0 108 108">
      <rect width="108" height="108" fill="#0B0C10" />
      <circle cx="54" cy="54" r="40" fill="#111319" />
      <circle cx="54" cy="54" r="41" fill="none" stroke="#222531" strokeWidth="1" />
      <circle cx="54" cy="54" r="31" fill="none" stroke="#191C25" strokeWidth="0.9" />
      {Array.from({ length: 12 }, (_, i) => {
        const major = i % 3 === 0;
        return (
          <line
            key={i}
            x1="54"
            y1="15.5"
            x2="54"
            y2={major ? '20.5' : '19'}
            stroke={major ? '#3E4558' : '#262B38'}
            strokeWidth={major ? '1.6' : '1.2'}
            strokeLinecap="round"
            transform={`rotate(${i * 30} 54 54)`}
          />
        );
      })}
      <path d="M33.5,55 A20.5,20.5 0 0,1 74.5,55" fill="none" stroke="#3E4454" strokeWidth="2" strokeLinecap="round" />
      <path d="M30.5,55.5 A23.5,23.5 0 0,1 77.5,55.5" fill="none" stroke="#F4F5F8" strokeWidth="5.2" strokeLinecap="round" />
      <rect x="26.5" y="48.5" width="12.3" height="24.5" rx="6" fill="#F4F5F8" />
      <rect x="35.6" y="50.8" width="3.6" height="19.9" rx="1.6" fill="#252936" />
      <line x1="30.8" y1="55.5" x2="30.8" y2="66" stroke="#C6CBD6" strokeWidth="1.2" strokeLinecap="round" />
      <rect x="69.2" y="48.5" width="12.3" height="24.5" rx="6" fill="#F4F5F8" />
      <rect x="68.8" y="50.8" width="3.6" height="19.9" rx="1.6" fill="#252936" />
      <line x1="77.2" y1="55.5" x2="77.2" y2="66" stroke="#C6CBD6" strokeWidth="1.2" strokeLinecap="round" />
      <line x1="45.2" y1="68.2" x2="45.2" y2="61.6" stroke="#677086" strokeWidth="2.8" strokeLinecap="round" />
      <line x1="49.6" y1="68.2" x2="49.6" y2="55.8" stroke="#DCE0EA" strokeWidth="2.8" strokeLinecap="round" />
      <line x1="54.0" y1="68.2" x2="54.0" y2="51.2" stroke="#4A9EFF" strokeWidth="2.8" strokeLinecap="round" />
      <line x1="58.4" y1="68.2" x2="58.4" y2="57.4" stroke="#4A9EFF" strokeWidth="2.8" strokeLinecap="round" />
      <line x1="62.8" y1="68.2" x2="62.8" y2="62.4" stroke="#677086" strokeWidth="2.8" strokeLinecap="round" />
    </svg>
  </div>
);

const Pill = ({ children, accent = false }: { children: ReactNode; accent?: boolean }) => (
  <span
    style={{
      display: 'inline-flex',
      alignItems: 'center',
      gap: 10,
      padding: '12px 22px',
      borderRadius: 999,
      background: accent ? 'rgba(74, 158, 255, 0.14)' : 'rgba(255, 255, 255, 0.06)',
      border: `1px solid ${accent ? 'rgba(74, 158, 255, 0.42)' : 'rgba(255, 255, 255, 0.14)'}`,
      color: accent ? '#7CB8FF' : '#E2E4EA',
      fontSize: 22,
      fontWeight: 600,
      whiteSpace: 'nowrap',
    }}
  >
    {children}
  </span>
);

const PhoneStatsMock = ({ scale = 1 }: { scale?: number }) => {
  const months = [0.68, 0.32, 0.56, 0.72, 0.70, 0.88, 0.64, 0.42, 0.62, 0.78, 0.54, 0.74];
  return (
    <div
      style={{
        width: 520,
        borderRadius: 62,
        padding: '22px 24px 26px',
        background: '#0D0E12',
        border: '2.5px solid rgba(255,255,255,0.22)',
        boxShadow: '0 36px 90px rgba(0,0,0,0.72), inset 0 0 0 6px #07080A',
        transform: `scale(${scale})`,
        transformOrigin: 'center center',
        position: 'relative',
        overflow: 'hidden',
      }}
    >
      {/* Internal micro-grid inside phone */}
      <svg
        width="520"
        height="1040"
        style={{ position: 'absolute', inset: 0, pointerEvents: 'none', opacity: 0.9 }}
      >
        <defs>
          <pattern id="phone-grid" width="32" height="32" patternUnits="userSpaceOnUse">
            <path d="M 32 0 L 0 0 0 32" fill="none" stroke="#FFFFFF" strokeOpacity="0.045" strokeWidth="1" />
          </pattern>
        </defs>
        <rect width="100%" height="100%" fill="url(#phone-grid)" />
      </svg>

      <div style={{ position: 'relative', zIndex: 1 }}>
        {/* Status bar */}
        <div
          style={{
            display: 'flex',
            justifyContent: 'space-between',
            alignItems: 'center',
            padding: '2px 14px 16px',
            fontSize: 18,
            fontWeight: 600,
            color: '#F4F5F8',
            fontVariantNumeric: 'tabular-nums',
          }}
        >
          <span>20:34</span>
          <div style={{ width: 96, height: 22, borderRadius: 20, background: '#050507' }} />
          <span style={{ letterSpacing: 2, fontSize: 15 }}>5G  88%</span>
        </div>

        {/* Header */}
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 16 }}>
          <div style={{ fontSize: 40, fontWeight: 800, letterSpacing: -1, color: '#F4F5F8' }}>统计</div>
          <div
            style={{
              width: 48,
              height: 48,
              borderRadius: 999,
              background: 'rgba(255,255,255,0.08)',
              border: '1px solid rgba(255,255,255,0.22)',
              boxShadow: 'inset 0 1px 0 rgba(255,255,255,0.35)',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'center',
              color: '#F4F5F8',
              fontSize: 22,
            }}
          >
            ⚙
          </div>
        </div>

        {/* Liquid Glass Segmented Control: 佩戴时长 | 听歌时长 */}
        <div
          style={{
            display: 'flex',
            padding: 5,
            borderRadius: 999,
            background: 'rgba(20, 21, 26, 0.72)',
            border: '1px solid rgba(255,255,255,0.16)',
            boxShadow: 'inset 0 1px 0 rgba(255,255,255,0.16)',
            marginBottom: 18,
          }}
        >
          <div
            style={{
              flex: 1,
              textAlign: 'center',
              padding: '10px 0',
              borderRadius: 999,
              background: 'rgba(255,255,255,0.13)',
              border: '1px solid rgba(255,255,255,0.28)',
              boxShadow: 'inset 0 1px 1px rgba(255,255,255,0.35), 0 4px 12px rgba(0,0,0,0.3)',
              color: '#7CB8FF',
              fontSize: 17,
              fontWeight: 700,
            }}
          >
            佩戴时长
          </div>
          <div
            style={{
              flex: 1,
              textAlign: 'center',
              padding: '10px 0',
              color: '#8E929E',
              fontSize: 17,
              fontWeight: 600,
            }}
          >
            听歌时长
          </div>
        </div>

        {/* Hero Stats Card */}
        <div style={{ ...glass, borderRadius: 28, padding: 20, marginBottom: 14 }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 8 }}>
            <span style={{ color: '#9A9EA9', fontSize: 16 }}>本周期累计佩戴</span>
            <span
              style={{
                padding: '4px 12px',
                borderRadius: 999,
                background: 'rgba(48, 209, 88, 0.14)',
                border: '1px solid rgba(48, 209, 88, 0.35)',
                color: '#5CE07E',
                fontSize: 14,
                fontWeight: 600,
                fontVariantNumeric: 'tabular-nums',
              }}
            >
              较去年 +365h
            </span>
          </div>
          <div
            style={{
              fontSize: 44,
              fontWeight: 800,
              color: '#F4F5F8',
              fontVariantNumeric: 'tabular-nums',
              marginBottom: 16,
              lineHeight: 1.05,
            }}
          >
            1320<span style={{ fontSize: 20, color: '#8E929E', fontWeight: 600 }}>h </span>
            46<span style={{ fontSize: 20, color: '#8E929E', fontWeight: 600 }}>min</span>
          </div>
          {/* Monthly bars */}
          <div
            style={{
              background: 'rgba(255,255,255,0.04)',
              border: '1px solid rgba(255,255,255,0.07)',
              borderRadius: 18,
              padding: '16px 14px 12px',
            }}
          >
            <div style={{ display: 'flex', alignItems: 'flex-end', gap: 10, height: 120 }}>
              {months.map((m, i) => (
                <div
                  key={i}
                  style={{
                    flex: 1,
                    height: `${Math.round(m * 100)}%`,
                    borderRadius: 999,
                    background: i === 5 ? '#4A9EFF' : '#E2E5EC',
                    opacity: i === 5 ? 1 : 0.82,
                  }}
                />
              ))}
            </div>
            <div
              style={{
                display: 'flex',
                justifyContent: 'space-between',
                marginTop: 8,
                color: '#6C707C',
                fontSize: 12,
                fontVariantNumeric: 'tabular-nums',
              }}
            >
              <span>1月</span>
              <span>4月</span>
              <span>7月</span>
              <span>10月</span>
              <span>12月</span>
            </div>
          </div>
        </div>

        {/* 2x2 Personal Records mini row */}
        <div style={{ display: 'flex', gap: 12, marginBottom: 14 }}>
          <div style={{ ...glass, flex: 1, borderRadius: 24, padding: 16 }}>
            <div style={{ color: '#8E929E', fontSize: 14, marginBottom: 6 }}>单日最长</div>
            <div style={{ fontSize: 26, fontWeight: 800, color: '#F4F5F8', fontVariantNumeric: 'tabular-nums' }}>
              12<span style={{ fontSize: 14, color: '#8E929E' }}>h </span>56<span style={{ fontSize: 14, color: '#8E929E' }}>min</span>
            </div>
            <div style={{ color: '#636773', fontSize: 13, marginTop: 4 }}>2026-11-05</div>
          </div>
          <div style={{ ...glass, flex: 1, borderRadius: 24, padding: 16 }}>
            <div style={{ color: '#8E929E', fontSize: 14, marginBottom: 6 }}>连续记录最长</div>
            <div style={{ fontSize: 26, fontWeight: 800, color: '#F4F5F8', fontVariantNumeric: 'tabular-nums' }}>
              150 <span style={{ fontSize: 15, color: '#8E929E' }}>天</span>
            </div>
            <div style={{ color: '#636773', fontSize: 13, marginTop: 4 }}>平均 71 dB(A)</div>
          </div>
        </div>

        {/* Most Used Device card */}
        <div
          style={{
            ...glass,
            borderRadius: 24,
            padding: '16px 18px',
            display: 'flex',
            alignItems: 'center',
            gap: 16,
            marginBottom: 18,
          }}
        >
          <div
            style={{
              width: 56,
              height: 44,
              borderRadius: 16,
              background: '#ECEEF3',
              position: 'relative',
              flexShrink: 0,
            }}
          >
            <div style={{ position: 'absolute', left: 0, right: 0, top: 15, height: 2, background: '#171920' }} />
            <div
              style={{
                position: 'absolute',
                left: '50%',
                top: 22,
                width: 5,
                height: 5,
                marginLeft: -2.5,
                borderRadius: 99,
                background: '#30D158',
              }}
            />
          </div>
          <div style={{ flex: 1 }}>
            <div style={{ color: '#8E929E', fontSize: 13 }}>最常戴耳机</div>
            <div style={{ color: '#F4F5F8', fontSize: 20, fontWeight: 700, marginTop: 2 }}>OPPO Enco Air4 Pro</div>
          </div>
          <div style={{ color: '#4A9EFF', fontSize: 18, fontWeight: 700, fontVariantNumeric: 'tabular-nums' }}>68.2%</div>
        </div>

        {/* Floating Liquid Glass Bottom Dock */}
        <div
          style={{
            display: 'flex',
            padding: 6,
            borderRadius: 999,
            background: 'rgba(26, 28, 34, 0.84)',
            border: '1px solid rgba(255,255,255,0.22)',
            boxShadow: 'inset 0 1px 1px rgba(255,255,255,0.3), 0 14px 36px rgba(0,0,0,0.65)',
          }}
        >
          {[
            { label: '今天', active: false },
            { label: '统计', active: true },
            { label: '设备', active: false },
          ].map((item) => (
            <div
              key={item.label}
              style={{
                flex: 1,
                textAlign: 'center',
                padding: '10px 0',
                borderRadius: 999,
                background: item.active ? 'rgba(255,255,255,0.14)' : 'transparent',
                border: item.active ? '1px solid rgba(255,255,255,0.28)' : '1px solid transparent',
                color: item.active ? '#4A9EFF' : '#B5B9C4',
                fontSize: 16,
                fontWeight: 700,
              }}
            >
              {item.label}
            </div>
          ))}
        </div>
      </div>
    </div>
  );
};

const HyperOsCardWidget = ({ style }: { style?: CSSProperties }) => (
  <div
    style={{
      ...glass,
      borderRadius: 28,
      padding: '22px 24px',
      width: 440,
      ...style,
    }}
  >
    <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 14 }}>
      <span style={{ fontSize: 16, fontFamily: t.mono, color: '#7CB8FF', letterSpacing: 1 }}>HYPEROS · LSPOSED</span>
      <span
        style={{
          display: 'inline-flex',
          alignItems: 'center',
          gap: 6,
          fontSize: 15,
          color: '#5CE07E',
          fontWeight: 600,
        }}
      >
        <i style={{ width: 8, height: 8, borderRadius: 99, background: '#30D158', display: 'inline-block' }} />
        免重启生效
      </span>
    </div>
    {/* Embedded HyperOS settings row preview */}
    <div
      style={{
        background: '#F4F5F8',
        borderRadius: 20,
        padding: '16px 18px',
        color: '#111216',
        display: 'flex',
        alignItems: 'center',
        justifyContent: 'space-between',
      }}
    >
      <div>
        <div style={{ fontSize: 21, fontWeight: 700 }}>耳机使用统计</div>
        <div style={{ fontSize: 14, color: '#636875', marginTop: 3, fontVariantNumeric: 'tabular-nums' }}>
          今日佩戴 4h 16min · 听歌 2h 48min
        </div>
      </div>
      <div style={{ fontSize: 24, color: '#8E93A0', fontWeight: 600 }}>›</div>
    </div>
    <div style={{ display: 'flex', gap: 10, marginTop: 14 }}>
      <span style={{ fontSize: 16, color: '#C2C7D4', fontWeight: 500 }}>蓝牙页 / 声音与触感自由挂载 · 可隐藏桌面图标</span>
    </div>
  </div>
);

const TimelineAndSafetyWidget = ({ style }: { style?: CSSProperties }) => {
  const hours = [0, 0, 0, 0, 0, 0, 0, 0.25, 0.65, 0.4, 0.2, 0.1, 0.5, 0.72, 0.85, 0.45, 0.3, 0.55, 0.78, 0.62, 0.94, 0.76, 0.42, 0.15];
  return (
    <div style={{ ...glass, borderRadius: 28, padding: '22px 24px', width: 440, ...style }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 12 }}>
        <span style={{ fontSize: 20, fontWeight: 700, color: '#F4F5F8' }}>24 小时双维度时间线</span>
        <div style={{ display: 'flex', gap: 12, fontSize: 14, color: '#A5AAB6' }}>
          <span>● 佩戴</span>
          <span style={{ color: '#4A9EFF' }}>● 听歌</span>
        </div>
      </div>
      <div style={{ display: 'flex', alignItems: 'flex-end', gap: 6, height: 74, marginBottom: 10 }}>
        {hours.map((v, i) => (
          <div
            key={i}
            style={{
              flex: 1,
              height: '100%',
              background: 'rgba(255,255,255,0.06)',
              borderRadius: 99,
              position: 'relative',
              overflow: 'hidden',
            }}
          >
            {v > 0 && (
              <div
                style={{
                  position: 'absolute',
                  left: 0,
                  right: 0,
                  bottom: 0,
                  height: `${Math.round(v * 100)}%`,
                  background: '#DCE0EA',
                  borderRadius: 99,
                }}
              />
            )}
            {v > 0.35 && (
              <div
                style={{
                  position: 'absolute',
                  left: 0,
                  right: 0,
                  bottom: 0,
                  height: `${Math.round(v * 64)}%`,
                  background: '#4A9EFF',
                  borderRadius: 99,
                }}
              />
            )}
          </div>
        ))}
      </div>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', paddingTop: 10, borderTop: '1px solid rgba(255,255,255,0.09)' }}>
        <span style={{ fontSize: 16, color: '#C2C7D4', fontWeight: 500 }}>平均等效音量 71 dB(A)</span>
        <span style={{ fontSize: 16, fontWeight: 700, color: '#5CE07E', fontVariantNumeric: 'tabular-nums' }}>&lt;85 dB 占 99.9%</span>
      </div>
    </div>
  );
};

const LiquidToggleWidget = ({ style }: { style?: CSSProperties }) => (
  <div
    style={{
      ...glass,
      borderRadius: 28,
      padding: '20px 24px',
      width: 440,
      display: 'flex',
      alignItems: 'center',
      justifyContent: 'space-between',
      ...style,
    }}
  >
    <div>
      <div style={{ fontSize: 20, fontWeight: 700, color: '#F4F5F8' }}>液态玻璃交互 · 物理拖拽回弹</div>
      <div style={{ fontSize: 16, color: '#C2C7D4', marginTop: 5 }}>圆形模糊展开 · 速度可调 · 纯本地 SQLite</div>
    </div>
    {/* iOS-style Liquid Glass toggle visual */}
    <div
      style={{
        width: 82,
        height: 38,
        borderRadius: 999,
        background: '#30D158',
        padding: 3,
        display: 'flex',
        justifyContent: 'flex-end',
        alignItems: 'center',
        flexShrink: 0,
        boxShadow: 'inset 0 2px 6px rgba(0,0,0,0.22)',
      }}
    >
      <div
        style={{
          width: 48,
          height: 32,
          borderRadius: 999,
          background: 'rgba(255,255,255,0.92)',
          border: '1px solid #FFFFFF',
          boxShadow: '0 4px 12px rgba(0,0,0,0.28)',
        }}
      />
    </div>
  </div>
);

/**
 * 16:9 CoolApk Horizontal Cover Banner (2400 x 1350)
 */
export const EarStatsBanner16x9 = () => (
  <AbsoluteFill style={{ fontFamily: t.font, color: t.ink, overflow: 'hidden' }}>
    <PosterGrid width={2400} height={1350} />
    <AbsoluteFill
      style={{
        padding: '108px 124px',
        display: 'flex',
        flexDirection: 'row',
        alignItems: 'center',
        justifyContent: 'space-between',
        gap: 64,
      }}
    >
      {/* Left Brand & Copy Column */}
      <div style={{ width: 960, display: 'flex', flexDirection: 'column', gap: 34 }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: 26 }}>
          <AppIconBadge size={116} />
          <div>
            <div style={{ fontSize: 22, fontFamily: t.mono, color: '#7CB8FF', letterSpacing: 2.2, marginBottom: 6 }}>
              ANDROID · HYPEROS · LSPOSED
            </div>
            <div style={{ fontSize: 54, fontWeight: 800, letterSpacing: -1.5, lineHeight: 1.05 }}>
              耳迹 <span style={{ color: '#8E929E', fontWeight: 600 }}>EarStats</span>
            </div>
          </div>
        </div>

        <div style={{ fontSize: 76, fontWeight: 800, letterSpacing: -2.5, lineHeight: 1.15, color: '#F4F5F8' }}>
          听见你的每一小时，
          <br />
          <span style={{ color: '#4A9EFF' }}>原生嵌进</span>系统设置。
        </div>

        <div style={{ fontSize: 28, color: '#A5AAB6', lineHeight: 1.55, maxWidth: 840 }}>
          蓝牙与有线耳机自动建档，精准区分佩戴时长与听歌时长。全套液态玻璃材质与物理拖拽动效，免 Root 可独立运行，开启 LSPosed 可无缝挂入 HyperOS 蓝牙与声音设置页。
        </div>

        <div style={{ display: 'flex', flexWrap: 'wrap', gap: 14, marginTop: 6 }}>
          <Pill accent>佩戴 / 听歌双维度</Pill>
          <Pill>24h 竖柱时间线</Pill>
          <Pill>听力安全 dB 估算</Pill>
          <Pill>HyperOS 原生嵌入</Pill>
          <Pill>AndroidLiquidGlass</Pill>
          <Pill>100% 本地 SQLite</Pill>
        </div>

        <div
          style={{
            marginTop: 22,
            paddingTop: 22,
            borderTop: '1px solid rgba(255,255,255,0.12)',
            display: 'flex',
            justifyContent: 'space-between',
            fontSize: 20,
            fontFamily: t.mono,
            color: '#6C707C',
            letterSpacing: 1.4,
          }}
        >
          <span>OPEN LOCAL STORAGE · ZERO CLOUD</span>
          <span>DARK &amp; LIGHT ADAPTIVE</span>
        </div>
      </div>

      {/* Right Visual Showcase Column: balanced 2-column height alignment */}
      <div style={{ flex: 1, height: '100%', display: 'flex', flexDirection: 'row', alignItems: 'center', justifyContent: 'flex-end', gap: 44 }}>
        <div
          style={{
            width: 472,
            height: 1040,
            display: 'flex',
            flexDirection: 'column',
            justifyContent: 'space-between',
          }}
        >
          <HyperOsCardWidget style={{ width: '100%' }} />
          <TimelineAndSafetyWidget style={{ width: '100%' }} />
          <LiquidToggleWidget style={{ width: '100%' }} />
          <div style={{ ...glass, borderRadius: 28, padding: '22px 24px', width: '100%' }}>
            <div style={{ fontSize: 20, fontWeight: 700, marginBottom: 14 }}>多耳机独立建档 · 个性化编辑</div>
            <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
              {[
                { name: 'OPPO Enco Air4 Pro', hrs: '900h 44m', pct: '68%', w: '68%', col: '#E6E8EF' },
                { name: 'AirPods Pro 3', hrs: '362h 40m', pct: '28%', w: '28%', col: '#4A9EFF' },
                { name: 'USB-C 有线耳机', hrs: '57h 21m', pct: '4%', w: '8%', col: '#707582' },
              ].map((d) => (
                <div key={d.name}>
                  <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: 16, marginBottom: 6 }}>
                    <span style={{ color: '#E8EAF0', fontWeight: 600 }}>{d.name}</span>
                    <span style={{ color: '#B8BDC9', fontVariantNumeric: 'tabular-nums' }}>
                      {d.hrs} · {d.pct}
                    </span>
                  </div>
                  <div style={{ height: 7, borderRadius: 99, background: 'rgba(255,255,255,0.08)', overflow: 'hidden' }}>
                    <div style={{ width: d.w, height: '100%', borderRadius: 99, background: d.col }} />
                  </div>
                </div>
              ))}
            </div>
          </div>
        </div>

        {/* Hero Phone centered flush with the 4-card stack */}
        <div style={{ width: 570, height: 1040, display: 'flex', alignItems: 'center', justifyContent: 'center', flexShrink: 0 }}>
          <PhoneStatsMock scale={1.08} />
        </div>
      </div>
    </AbsoluteFill>
  </AbsoluteFill>
);

/**
 * 3:4 Vertical Editorial Poster (1600 x 2133)
 */
export const EarStatsPoster3x4 = () => (
  <AbsoluteFill style={{ fontFamily: t.font, color: t.ink, overflow: 'hidden' }}>
    <PosterGrid width={1600} height={2133} />
    <AbsoluteFill
      style={{
        padding: '104px 104px 88px',
        display: 'flex',
        flexDirection: 'column',
        justifyContent: 'space-between',
      }}
    >
      {/* Top Hero Header */}
      <div style={{ display: 'flex', flexDirection: 'column', gap: 28 }}>
        <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between' }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: 24 }}>
            <AppIconBadge size={108} />
            <div>
              <div style={{ fontSize: 48, fontWeight: 800, letterSpacing: -1.5 }}>
                耳迹 <span style={{ color: '#8E929E', fontWeight: 600 }}>EarStats</span>
              </div>
              <div style={{ fontSize: 22, color: '#7CB8FF', fontFamily: t.mono, letterSpacing: 1.8, marginTop: 4 }}>
                HEADPHONE TELEMETRY FOR ANDROID &amp; HYPEROS
              </div>
            </div>
          </div>
          <Pill accent>免 Root / LSPosed 双模式</Pill>
        </div>

        <div style={{ fontSize: 78, fontWeight: 800, letterSpacing: -2.8, lineHeight: 1.14 }}>
          为耳机而生的精密时长仪
        </div>
        <div style={{ fontSize: 27, color: '#B2B7C4', lineHeight: 1.48 }}>
          蓝牙与有线耳机自动区分佩戴与听歌时长，原生嵌入 HyperOS 系统设置，搭载全套液态玻璃与物理阻尼动效。
        </div>

        <div style={{ display: 'flex', flexWrap: 'wrap', gap: 14 }}>
          <Pill accent>佩戴 · 听歌分开计</Pill>
          <Pill>24h 竖柱时间线</Pill>
          <Pill>聆听日历热力图</Pill>
          <Pill>HyperOS 设置原生嵌入</Pill>
          <Pill>全套液态玻璃动效</Pill>
        </div>
      </div>

      {/* Center Stage: Hero Phone + 4 Flush-Aligned Glass Feature Cards */}
      <div
        style={{
          flex: 1,
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'space-between',
          gap: 54,
          margin: '28px 0 24px',
        }}
      >
        <div style={{ width: 630, height: 1140, display: 'flex', alignItems: 'center', justifyContent: 'center', flexShrink: 0 }}>
          <PhoneStatsMock scale={1.19} />
        </div>

        <div style={{ flex: 1, height: 1140, display: 'flex', flexDirection: 'column', justifyContent: 'space-between', alignItems: 'stretch' }}>
          <HyperOsCardWidget style={{ width: '100%', padding: '26px 28px' }} />
          <TimelineAndSafetyWidget style={{ width: '100%', padding: '26px 28px' }} />
          <LiquidToggleWidget style={{ width: '100%', padding: '24px 28px' }} />
          <div style={{ ...glass, borderRadius: 28, padding: '26px 28px' }}>
            <div style={{ fontSize: 21, fontWeight: 700, marginBottom: 16 }}>多耳机独立建档 · 个性化编辑</div>
            <div style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
              {[
                { name: 'OPPO Enco Air4 Pro', hrs: '900h 44m', pct: '68%', w: '68%', col: '#E6E8EF' },
                { name: 'AirPods Pro 3', hrs: '362h 40m', pct: '28%', w: '28%', col: '#4A9EFF' },
                { name: 'USB-C 有线耳机', hrs: '57h 21m', pct: '4%', w: '8%', col: '#707582' },
              ].map((d) => (
                <div key={d.name}>
                  <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: 17, marginBottom: 7 }}>
                    <span style={{ color: '#E8EAF0', fontWeight: 600 }}>{d.name}</span>
                    <span style={{ color: '#B8BDC9', fontVariantNumeric: 'tabular-nums' }}>
                      {d.hrs} · {d.pct}
                    </span>
                  </div>
                  <div style={{ height: 8, borderRadius: 99, background: 'rgba(255,255,255,0.08)', overflow: 'hidden' }}>
                    <div style={{ width: d.w, height: '100%', borderRadius: 99, background: d.col }} />
                  </div>
                </div>
              ))}
            </div>
          </div>
        </div>
      </div>

      {/* Bottom Footer */}
      <div
        style={{
          paddingTop: 22,
          borderTop: '1px solid rgba(255,255,255,0.14)',
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: 'center',
          fontSize: 20,
          fontFamily: t.mono,
          color: '#7B808E',
          letterSpacing: 1.5,
        }}
      >
        <span>EARSTATS · 100% LOCAL SQLITE · ZERO CLOUD</span>
        <span>LIQUID GLASS · DARK &amp; LIGHT</span>
      </div>
    </AbsoluteFill>
  </AbsoluteFill>
);
