import React from 'react';

/** The button every ad has. */
export const AdButton: React.FC<{children: React.ReactNode; bg: string; color?: string; size?: number}> = ({children, bg, color = '#fff', size = 40}) => (
  <div style={{background: bg, color, borderRadius: 999, padding: `${size * 0.42}px ${size}px`, fontSize: size, fontWeight: 800, textAlign: 'center', letterSpacing: '-0.01em'}}>{children}</div>
);
