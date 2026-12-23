import React from 'react';
import {C, F} from '../theme';
import {clamp01, lerp, money} from '../lib/anim';
import {ICONS, LOGO_PATH, type IconName} from './icons';

/**
 * Roz Budget's own screens, rebuilt in dp from the Compose source so they stay sharp at any size and every
 * key, row and chart can be animated. All figures are made up.
 */

export const DP_W = 412;
export const DP_H = 915;

export const Icon: React.FC<{name: IconName; size?: number; color?: string; style?: React.CSSProperties}> = ({name, size = 24, color = C.text, style}) => (
  <svg width={size} height={size} viewBox={ICONS[name][1]} style={{display: 'block', flexShrink: 0, ...style}}>
    <path d={ICONS[name][0]} fill={color} />
  </svg>
);

export const Logo: React.FC<{size: number; color?: string; style?: React.CSSProperties}> = ({size, color = C.lime, style}) => (
  <svg width={size} height={size} viewBox="0 0 1024 1024" style={{display: 'block', flexShrink: 0, ...style}}>
    <path d={LOGO_PATH} fill={color} />
  </svg>
);

type TextKind = 'hero' | 'entry' | 'titleLarge' | 'titleMedium' | 'bodyLarge' | 'bodyMedium' | 'bodySmall' | 'labelLarge' | 'labelMedium' | 'amountRow' | 'amountSmall' | 'key';
const TYPE: Record<TextKind, React.CSSProperties> = {
  hero: {fontSize: 40, lineHeight: '46px', fontWeight: 700},
  entry: {fontSize: 48, lineHeight: '56px', fontWeight: 700},
  titleLarge: {fontSize: 22, lineHeight: '28px', fontWeight: 500},
  titleMedium: {fontSize: 16, lineHeight: '24px', fontWeight: 600, letterSpacing: 0.15},
  bodyLarge: {fontSize: 16, lineHeight: '24px', fontWeight: 400, letterSpacing: 0.5},
  bodyMedium: {fontSize: 14, lineHeight: '20px', fontWeight: 400, letterSpacing: 0.25},
  bodySmall: {fontSize: 12, lineHeight: '16px', fontWeight: 400, letterSpacing: 0.4},
  labelLarge: {fontSize: 14, lineHeight: '20px', fontWeight: 500, letterSpacing: 0.1},
  labelMedium: {fontSize: 12, lineHeight: '16px', fontWeight: 500, letterSpacing: 0.5},
  amountRow: {fontSize: 16, lineHeight: '22px', fontWeight: 600},
  amountSmall: {fontSize: 13, lineHeight: '18px', fontWeight: 500},
  key: {fontSize: 26, lineHeight: '32px', fontWeight: 500},
};

export const T: React.FC<{k: TextKind; color?: string; children: React.ReactNode; style?: React.CSSProperties}> = ({k, color = C.text, children, style}) => (
  <div style={{fontFamily: F.app, fontVariantNumeric: 'tabular-nums', whiteSpace: 'nowrap', color, ...TYPE[k], ...style}}>{children}</div>
);

export const Badge: React.FC<{icon: IconName; color: string; size?: number; tint?: number}> = ({icon, color, size = 40, tint = 0.22}) => (
  <div
    style={{
      width: size,
      height: size,
      borderRadius: '50%',
      flexShrink: 0,
      display: 'grid',
      placeItems: 'center',
      background: `color-mix(in srgb, ${color} ${tint * 100}%, transparent)`,
    }}
  >
    <Icon name={icon} size={size * 0.55} color={color} />
  </div>
);

export const Chip: React.FC<{label: string; icon?: IconName; iconColor?: string; selected?: 'soft' | 'lime' | false; press?: number}> = ({label, icon, iconColor = C.lime, selected = false, press = 0}) => (
  <div
    style={{
      height: 32,
      borderRadius: 10,
      display: 'flex',
      alignItems: 'center',
      gap: 8,
      padding: icon ? '0 16px 0 8px' : '0 16px',
      border: `1px solid ${selected ? 'transparent' : C.border}`,
      background: selected === 'lime' ? C.lime : selected === 'soft' ? C.limeSoft : 'transparent',
      transform: `scale(${1 - 0.06 * press})`,
      flexShrink: 0,
    }}
  >
    {icon ? <Icon name={icon} size={18} color={iconColor} /> : null}
    <T k="labelLarge" color={selected === 'lime' ? C.onLime : C.text}>
      {label}
    </T>
  </div>
);

export const StatusBar: React.FC<{time?: string}> = ({time = '1:05'}) => (
  <div style={{position: 'absolute', inset: '0 0 auto 0', height: 44, zIndex: 5}}>
    <T k="labelLarge" style={{position: 'absolute', left: 28, top: 13, fontWeight: 600}}>
      {time}
    </T>
    <div style={{position: 'absolute', left: DP_W / 2 - 11, top: 12, width: 22, height: 22, borderRadius: '50%', background: '#000', boxShadow: 'inset 0 0 0 1.5px #10151a'}} />
    <svg width={58} height={16} viewBox="0 0 58 16" style={{position: 'absolute', right: 24, top: 15}}>
      <path d="M8 13.5 L1 5.2 A10.5 10.5 0 0 1 15 5.2 Z" fill={C.text} />
      <path d="M33 1.5 V13.5 H21 Z" fill={C.text} />
      <rect x={41} y={2} width={9} height={12.5} rx={2} fill={C.text} />
      <rect x={43.6} y={0.6} width={3.8} height={2} rx={0.8} fill={C.text} />
    </svg>
  </div>
);

/** What belongs to the phone and not to the app: the status bar, the camera and the gesture bar. */
const System: React.FC<{time?: string}> = ({time}) => (
  <>
    <StatusBar time={time} />
    <div style={{position: 'absolute', bottom: 8, left: DP_W / 2 - 54, width: 108, height: 4, borderRadius: 2, background: C.text2, zIndex: 6}} />
  </>
);
const InPages = React.createContext(false);

export const Screen: React.FC<{children: React.ReactNode; time?: string; bg?: string}> = ({children, time, bg = C.bg}) => (
  <div style={{position: 'absolute', left: 0, top: 0, width: DP_W, height: DP_H, background: bg, overflow: 'hidden'}}>
    {children}
    {React.useContext(InPages) ? null : <System time={time} />}
  </div>
);

/** Several screens in one phone: they slide over each other while the clock and the camera stay put. */
export const Pages: React.FC<{children: React.ReactNode; time?: string}> = ({children, time}) => (
  <InPages.Provider value>
    {children}
    <System time={time} />
  </InPages.Provider>
);

export type Category = {name: string; group: string; icon: IconName; color: string};
export const CATEGORIES = {
  coffee: {name: 'Coffee', group: 'Food & Drinks', icon: 'coffee', color: C.orange},
  lunch: {name: 'Office lunch', group: 'Food & Drinks', icon: 'lunch_dining', color: C.orange},
  restaurants: {name: 'Restaurants', group: 'Food & Drinks', icon: 'restaurant_menu', color: C.orange},
  groceries: {name: 'Supermarkets', group: 'Shopping', icon: 'grocery', color: C.sky},
  fuel: {name: 'Fuel', group: 'Vehicle', icon: 'local_gas_station', color: C.violet},
  taxi: {name: 'Taxi', group: 'Transportation', icon: 'local_taxi', color: '#818CF8'},
  rent: {name: 'Rent', group: 'Housing', icon: 'home', color: C.amber},
  subs: {name: 'Online subscriptions', group: 'Communication, PC', icon: 'subscriptions', color: C.cyan},
} as const satisfies Record<string, Category>;

const KEYS = ['1', '2', '3', '4', '5', '6', '7', '8', '9', '00', '0', '.'] as const;
export type KeyName = (typeof KEYS)[number] | 'back' | '+' | 'save';

/** `press` maps a key to 0…1, how far it is pushed in. */
export const Keypad: React.FC<{press?: Partial<Record<KeyName, number>>; saveEnabled?: number}> = ({press = {}, saveEnabled = 1}) => {
  const gap = 8;
  const w = (DP_W - 24 - gap * 3) / 4;
  const key = (id: KeyName, col: number, row: number, content: React.ReactNode, bg: string, h = 60, r = 16) => {
    const p = clamp01(press[id] ?? 0);
    return (
      <div
        key={id}
        style={{
          position: 'absolute',
          left: 12 + col * (w + gap),
          top: 8 + row * (60 + gap),
          width: w,
          height: h,
          borderRadius: lerp(r, r * 0.7, p),
          display: 'grid',
          placeItems: 'center',
          background: bg,
          transform: `scale(${1 - 0.07 * p})`,
          boxShadow: p > 0 && id !== 'save' ? `inset 0 0 0 100px color-mix(in srgb, ${C.lime} ${p * 26}%, transparent)` : undefined,
          filter: id === 'save' ? `brightness(${1 + 0.18 * p})` : undefined,
        }}
      >
        {content}
      </div>
    );
  };
  return (
    <div style={{position: 'absolute', left: 0, right: 0, bottom: 0, height: 60 * 4 + gap * 5 + 26, background: C.surface}}>
      {KEYS.map((k, i) => key(k, i % 3, Math.floor(i / 3), <T k="key">{k}</T>, C.surfaceHigh))}
      {key('back', 3, 0, <Icon name="backspace" size={24} />, C.surfaceHighest)}
      {key('+', 3, 1, <Icon name="add" size={24} />, C.surfaceHighest)}
      {key(
        'save',
        3,
        2,
        <T k="titleMedium" color={C.onLime} style={{fontSize: 18, fontWeight: 700, opacity: lerp(0.6, 1, saveEnabled)}}>
          Save
        </T>,
        `color-mix(in srgb, ${C.lime} ${lerp(45, 100, saveEnabled)}%, ${C.surface})`,
        128,
        20,
      )}
    </div>
  );
};

export const AddExpense: React.FC<{
  amount: string;
  expression?: string;
  category?: Category | null;
  categoryPop?: number;
  press?: Partial<Record<KeyName, number>>;
  chipPress?: number;
  suggested?: Category[];
  /** 0…1: the "saved" banner. */
  banner?: number;
  bannerText?: string;
  caret?: boolean;
  time?: string;
}> = ({amount, expression = '', category = null, categoryPop = 1, press, chipPress = 0, suggested = [CATEGORIES.lunch, CATEGORIES.coffee, CATEGORIES.fuel, CATEGORIES.taxi, CATEGORIES.groceries], banner = 0, bannerText = '', time}) => (
  <Screen time={time}>
    <div style={{position: 'absolute', top: 44, left: 0, right: 0, height: 64, display: 'flex', alignItems: 'center', padding: '0 12px 0 16px', gap: 16}}>
      <Icon name="close" />
      <T k="titleLarge" style={{flex: 1}}>
        Add expense
      </T>
      <Chip label="Keep adding" selected="soft" />
    </div>
    <div style={{position: 'absolute', top: 116, left: 0, right: 0, textAlign: 'center'}}>
      <T k="titleLarge" color={C.text2} style={{height: 28, fontWeight: 400, opacity: expression ? 1 : 0}}>
        {expression || ' '}
      </T>
      <T k="entry" style={{marginTop: 2, color: amount === '0' ? C.muted : C.text}}>
        $ {amount}
      </T>
    </div>
    <div style={{position: 'absolute', top: 218, left: 16, right: 16, height: 62, borderRadius: 16, background: C.surfaceAlt, display: 'flex', alignItems: 'center', padding: '0 14px 0 12px', gap: 12}}>
      {category ? (
        <>
          <div style={{transform: `scale(${categoryPop})`}}>
            <Badge icon={category.icon} color={category.color} size={36} />
          </div>
          <div style={{flex: 1, opacity: clamp01(categoryPop)}}>
            <T k="titleMedium" style={{lineHeight: '22px'}}>
              {category.name}
            </T>
            <T k="bodySmall" color={C.text2}>
              {category.group}
            </T>
          </div>
        </>
      ) : (
        <>
          <Badge icon="sell" color={C.muted} size={36} tint={0.14} />
          <T k="titleMedium" color={C.text2} style={{flex: 1, fontWeight: 500}}>
            Choose a category
          </T>
        </>
      )}
      <Icon name="expand_more" color={C.text2} />
    </div>
    <div style={{position: 'absolute', top: 296, left: 16, display: 'flex', gap: 8}}>
      <Chip label="Today" selected="soft" />
      <Chip label="Yesterday" />
      <Chip label="Pick date" icon="calendar_today" />
    </div>
    <div style={{position: 'absolute', top: 338, left: 16, display: 'flex', gap: 20, alignItems: 'center'}}>
      <Chip label="1:05 pm" icon="schedule" />
      <div style={{display: 'flex', gap: 8, alignItems: 'center'}}>
        <Icon name="edit_note" size={20} color={C.lime} />
        <T k="labelLarge" color={C.lime}>
          Add note
        </T>
      </div>
    </div>
    <div style={{position: 'absolute', top: 394, left: 16, right: 28, display: 'flex', justifyContent: 'space-between'}}>
      <T k="labelLarge" color={C.text2}>
        Suggested
      </T>
      <T k="labelLarge" color={C.lime}>
        All categories
      </T>
    </div>
    <div style={{position: 'absolute', top: 430, left: 16, right: 16, display: 'flex', flexWrap: 'wrap', gap: '14px 8px'}}>
      {suggested.map((c, i) => (
        <Chip key={c.name} label={c.name} icon={c.icon} iconColor={category?.name === c.name ? C.onLime : c.color} selected={category?.name === c.name ? 'lime' : false} press={i === 0 ? chipPress : 0} />
      ))}
    </div>
    {banner > 0 ? (
      <div
        style={{
          position: 'absolute',
          left: 16,
          right: 16,
          bottom: 318,
          height: 48,
          borderRadius: 12,
          background: C.limeSoft,
          display: 'flex',
          alignItems: 'center',
          padding: '0 16px 0 12px',
          gap: 10,
          opacity: clamp01(banner * 1.6),
          transform: `translateY(${(1 - banner) * 26}px) scale(${lerp(0.94, 1, banner)})`,
        }}
      >
        <Icon name="check_circle" size={22} color={C.lime} />
        <T k="labelLarge" style={{flex: 1}}>
          {bannerText}
        </T>
        <T k="labelLarge" color={C.lime}>
          Undo
        </T>
      </div>
    ) : null}
    <Keypad press={press} saveEnabled={amount === '0' ? 0 : 1} />
  </Screen>
);

export type Row = {cat: Category; title?: string; note: string; amount: number};

export const TransactionRow: React.FC<{row: Row; style?: React.CSSProperties; highlight?: number}> = ({row, style, highlight = 0}) => (
  <div style={{display: 'flex', alignItems: 'center', gap: 14, padding: '8px 16px', height: 60, boxSizing: 'border-box', background: highlight ? `color-mix(in srgb, ${C.lime} ${highlight * 14}%, transparent)` : undefined, ...style}}>
    <Badge icon={row.cat.icon} color={row.cat.color} />
    <div style={{flex: 1, minWidth: 0}}>
      <T k="bodyLarge" style={{lineHeight: '22px'}}>
        {row.title ?? row.cat.name}
      </T>
      <T k="bodySmall" color={C.text2}>
        {row.note}
      </T>
    </div>
    <T k="amountRow">$ {money(row.amount)}</T>
  </div>
);

export const BottomNav: React.FC<{active: 0 | 1 | 2}> = ({active}) => {
  const items: [string, IconName][] = [
    ['Home', active === 0 ? 'home_fill' : 'home'],
    ['Explore', 'query_stats'],
    ['Insights', active === 2 ? 'insights_fill' : 'insights'],
  ];
  return (
    <div style={{position: 'absolute', left: 0, right: 0, bottom: 0, height: 104, background: C.surfaceAlt, display: 'flex', paddingBottom: 24, boxSizing: 'border-box'}}>
      {items.map(([label, icon], i) => (
        <div key={label} style={{flex: 1, display: 'flex', flexDirection: 'column', alignItems: 'center', justifyContent: 'center', gap: 4}}>
          <div style={{width: 64, height: 32, borderRadius: 16, display: 'grid', placeItems: 'center', background: i === active ? `color-mix(in srgb, ${C.lime} 30%, ${C.surfaceAlt})` : undefined}}>
            <Icon name={icon} color={i === active ? C.text : C.muted} />
          </div>
          <T k="labelMedium" color={i === active ? C.text : C.muted}>
            {label}
          </T>
        </div>
      ))}
    </div>
  );
};

export type Slice = {name: string; color: string; amount: number};

export const Home: React.FC<{
  total: number;
  slices: Slice[];
  rows: Row[];
  todayTotal?: number;
  /** 0…1: the first row growing in. */
  firstRow?: number;
  highlight?: number;
  fabPress?: number;
  time?: string;
  scroll?: number;
  /** Everything below the summary, day by day, in place of today's `rows` and yesterday. */
  days?: {label: string; rows: Row[]}[];
}> = ({total, slices, rows, todayTotal, firstRow = 1, highlight = 0, fabPress = 0, time, scroll = 0, days}) => {
  const sum = slices.reduce((a, s) => a + s.amount, 0);
  const today = todayTotal ?? rows.reduce((a, r) => a + r.amount, 0);
  return (
    <Screen time={time}>
      <div style={{position: 'absolute', inset: 0, transform: scroll ? `translateY(${-scroll}px)` : undefined}}>
      <div style={{position: 'absolute', top: 116, left: 24, display: 'flex', alignItems: 'center', gap: 22}}>
        <Icon name="chevron_left" />
        <T k="titleMedium">December 2026</T>
        <Icon name="chevron_right" color={C.border} />
      </div>
      <T k="hero" style={{position: 'absolute', top: 152, left: 24}}>
        $ {money(total)}
      </T>
      <div style={{position: 'absolute', top: 204, left: 24, display: 'flex', alignItems: 'center', gap: 6}}>
        <Icon name="trending_down" size={18} color={C.success} />
        <T k="bodyMedium" color={C.success}>
          4% vs Nov
        </T>
        <T k="bodyMedium" color={C.text2}>
          · $ 173.94/day
        </T>
      </div>
      <div style={{position: 'absolute', top: 236, left: 24, right: 24, height: 12, borderRadius: 6, overflow: 'hidden', display: 'flex', gap: 2}}>
        {slices.map((s) => (
          <div key={s.name} style={{flex: s.amount / sum, background: s.color}} />
        ))}
      </div>
      <div style={{position: 'absolute', top: 256, left: 24, display: 'flex', gap: 14}}>
        {slices.slice(0, 3).map((s) => (
          <div key={s.name} style={{display: 'flex', gap: 4, alignItems: 'center'}}>
            <div style={{width: 8, height: 8, borderRadius: 4, background: s.color}} />
            <T k="labelMedium" color={C.text2}>
              {s.name} {Math.round((s.amount / sum) * 100)}%
            </T>
          </div>
        ))}
      </div>
      <T k="bodyMedium" color={C.text2} style={{position: 'absolute', top: 288, left: 24}}>
        Today $ {money(today)} · This week $ {money(today + 214.3)}
      </T>
      {days ? (
        <div style={{position: 'absolute', top: 328, left: 0, right: 0}}>
          {days.map((d) => (
            <div key={d.label}>
              <div style={{display: 'flex', justifyContent: 'space-between', padding: '8px 16px 4px'}}>
                <T k="labelLarge" color={C.text2}>
                  {d.label}
                </T>
                <T k="amountSmall">$ {money(d.rows.reduce((a, r) => a + r.amount, 0))}</T>
              </div>
              {d.rows.map((r, i) => (
                <TransactionRow key={i} row={r} />
              ))}
            </div>
          ))}
        </div>
      ) : (
      <div style={{position: 'absolute', top: 328, left: 0, right: 0}}>
        <div style={{display: 'flex', justifyContent: 'space-between', padding: '4px 16px'}}>
          <T k="labelLarge" color={C.text2}>
            Today
          </T>
          <T k="amountSmall">$ {money(today)}</T>
        </div>
        {rows.map((r, i) => (
          <div key={`${r.note}${r.amount}`} style={i === 0 ? {height: 60 * firstRow, opacity: clamp01(firstRow * 1.4 - 0.4), overflow: 'hidden'} : undefined}>
            <TransactionRow row={r} highlight={i === 0 ? highlight : 0} />
          </div>
        ))}
        <div style={{display: 'flex', justifyContent: 'space-between', padding: '12px 16px 4px'}}>
          <T k="labelLarge" color={C.text2}>
            Yesterday
          </T>
          <T k="amountSmall">$ 96.10</T>
        </div>
        <TransactionRow row={{cat: CATEGORIES.groceries, note: 'Shopping · 6:20 pm', amount: 82.3}} />
        <TransactionRow row={{cat: CATEGORIES.taxi, note: 'Transportation · 9:05 am', amount: 13.8}} />
      </div>
      )}
      </div>
      <div style={{position: 'absolute', top: 0, left: 0, right: 0, height: 108, background: C.bg}}>
        <div style={{position: 'absolute', top: 44, left: 16, right: 16, height: 64, display: 'flex', alignItems: 'center'}}>
          <T k="titleLarge" style={{flex: 1}}>
            Roz Budget
          </T>
          <Icon name="settings" color={C.text2} />
        </div>
      </div>
      <div
        style={{
          position: 'absolute',
          right: 16,
          bottom: 120,
          width: 64,
          height: 64,
          borderRadius: 20,
          background: C.lime,
          display: 'grid',
          placeItems: 'center',
          boxShadow: '0 6px 16px rgba(0,0,0,.45)',
          transform: `scale(${1 - 0.1 * fabPress})`,
          filter: `brightness(${1 + 0.15 * fabPress})`,
        }}
      >
        <Icon name="add" size={32} color={C.onLime} />
      </div>
      <BottomNav active={0} />
    </Screen>
  );
};

/** The Insights donut: slices swept clockwise from the top, `grow` 0…1 draws them in. */
export const Donut: React.FC<{slices: Slice[]; size: number; thickness: number; grow?: number; gap?: number; lift?: (i: number) => number; children?: React.ReactNode}> = ({slices, size, thickness, grow = 1, gap = 1.6, lift, children}) => {
  const sum = slices.reduce((a, s) => a + s.amount, 0);
  const r = (size - thickness) / 2;
  let a = -90;
  return (
    <div style={{position: 'relative', width: size, height: size}}>
      <svg width={size} height={size} viewBox={`${-size / 2} ${-size / 2} ${size} ${size}`} style={{overflow: 'visible', display: 'block'}}>
        {slices.map((s, i) => {
          const sweep = (s.amount / sum) * 360 * grow;
          const from = a + gap / 2;
          const to = a + Math.max(gap / 2 + 0.01, sweep - gap / 2);
          const mid = ((from + to) / 2 / 180) * Math.PI;
          a += sweep;
          if (sweep < gap) return null;
          const pt = (deg: number) => [Math.cos((deg / 180) * Math.PI) * r, Math.sin((deg / 180) * Math.PI) * r];
          const [x0, y0] = pt(from);
          const [x1, y1] = pt(to);
          const l = lift?.(i) ?? 0;
          return (
            <path
              key={s.name}
              d={`M ${x0} ${y0} A ${r} ${r} 0 ${to - from > 180 ? 1 : 0} 1 ${x1} ${y1}`}
              stroke={s.color}
              strokeWidth={thickness * (1 + l * 0.18)}
              fill="none"
              transform={`translate(${Math.cos(mid) * l * size * 0.04} ${Math.sin(mid) * l * size * 0.04})`}
            />
          );
        })}
      </svg>
      <div style={{position: 'absolute', inset: 0, display: 'grid', placeItems: 'center', textAlign: 'center'}}>
        <div>{children}</div>
      </div>
    </div>
  );
};

export const HighlightRow: React.FC<{icon: IconName; color: string; title: string; body: React.ReactNode; chevron?: boolean; style?: React.CSSProperties}> = ({icon, color, title, body, chevron = true, style}) => (
  <div style={{display: 'flex', alignItems: 'center', gap: 12, padding: '8px 0', ...style}}>
    <Badge icon={icon} color={color} size={36} tint={0.16} />
    <div style={{flex: 1}}>
      <T k="titleMedium" style={{lineHeight: '22px'}}>
        {title}
      </T>
      <T k="bodyMedium" color={C.text2} style={{whiteSpace: 'normal'}}>
        {body}
      </T>
    </div>
    {chevron ? <Icon name="chevron_right" size={22} color={C.text2} /> : null}
  </div>
);

export const Card: React.FC<{title?: string; children: React.ReactNode; style?: React.CSSProperties}> = ({title, children, style}) => (
  <div style={{margin: '6px 16px', borderRadius: 22, background: C.surface, border: `1px solid ${C.border}`, padding: 16, ...style}}>
    {title ? (
      <T k="titleMedium" style={{marginBottom: 8}}>
        {title}
      </T>
    ) : null}
    {children}
  </div>
);

export const SLICES: Slice[] = [
  {name: 'Housing', color: C.amber, amount: 1450},
  {name: 'Shopping', color: C.sky, amount: 1021.4},
  {name: 'Food & Drinks', color: C.orange, amount: 749.2},
  {name: 'Vehicle', color: C.violet, amount: 317.9},
  {name: 'Fun', color: C.green, amount: 178.5},
  {name: 'Subscriptions', color: C.cyan, amount: 109.7},
];

export const InsightsScreen: React.FC<{grow?: number; scroll?: number; time?: string; hide?: boolean}> = ({grow = 1, scroll = 0, time}) => {
  const total = SLICES.reduce((a, s) => a + s.amount, 0);
  return (
    <Screen time={time}>
      <div style={{position: 'absolute', top: 108, left: 0, right: 0, transform: `translateY(${-scroll}px)`}}>
        <div style={{display: 'flex', alignItems: 'center', justifyContent: 'space-between', padding: '6px 16px 10px'}}>
          <Icon name="chevron_left" />
          <div style={{textAlign: 'center'}}>
            <T k="titleMedium">December 2026</T>
            <T k="bodySmall" color={C.text2}>
              This month
            </T>
          </div>
          <Icon name="chevron_right" />
        </div>
        <Card title="Categories">
          <div style={{display: 'grid', placeItems: 'center', padding: '6px 0 14px'}}>
            <Donut slices={SLICES} size={190} thickness={23} grow={grow}>
              <T k="bodySmall" color={C.text2}>
                Total
              </T>
              <T k="titleLarge" style={{fontWeight: 700}}>
                $ {(total / 1000 * grow).toFixed(1)}K
              </T>
            </Donut>
          </div>
          {SLICES.slice(0, 5).map((s, i) => (
            <div key={s.name} style={{display: 'flex', alignItems: 'center', gap: 10, height: 36, opacity: clamp01(grow * 3 - i * 0.35)}}>
              <div style={{width: 10, height: 10, borderRadius: 5, background: s.color}} />
              <T k="bodyLarge" style={{flex: 1, letterSpacing: 0.2}}>
                {s.name}
              </T>
              <T k="bodySmall" color={C.text2} style={{width: 34, textAlign: 'right'}}>
                {Math.round((s.amount / total) * 100)}%
              </T>
              <T k="amountRow" style={{width: 96, textAlign: 'right'}}>
                $ {money(s.amount * grow)}
              </T>
            </div>
          ))}
        </Card>
        <Card title="Highlights">
          <HighlightRow icon="event_repeat" color={C.info} title="Recurring: Budget app" body={<>About $ 9.99 a month for 7 months in Online subscriptions</>} />
          <HighlightRow icon="speed" color={C.error} title="On pace for $ 4,180" body="9% above a usual month ($ 3,835)" />
          <HighlightRow icon="savings" color={C.success} title="6 no-spend days" body="Longest run: 3 days, 8 – 10 Dec" />
        </Card>
      </div>
      <div style={{position: 'absolute', top: 0, left: 0, right: 0, height: 108, background: C.bg}}>
        <div style={{position: 'absolute', top: 44, left: 16, right: 16, height: 64, display: 'flex', alignItems: 'center', gap: 24}}>
          <T k="titleLarge" style={{flex: 1}}>
            Insights
          </T>
          <Icon name="compare_arrows" color={C.text2} />
          <Icon name="table_chart" color={C.text2} />
        </div>
      </div>
      <BottomNav active={2} />
    </Screen>
  );
};
