interface LogoProps {
  /** Diameter of the big face, in px. */
  size?: number;
  /** 'tile' = inside a plum rounded-square (header, favicon). 'standalone' = mark alone on the page background. */
  variant?: 'tile' | 'standalone';
  /** Outer tile box size, only used when variant is 'tile'. Spec fixes this at 26 (header) or 32 (app icon). */
  tileSize?: number;
}

export function Logo({ size = 22, variant = 'standalone', tileSize = 26 }: LogoProps) {
  const bigSize = size;
  const smallSize = bigSize * 0.82;
  const smallLeft = bigSize * 0.44;
  const smallTop = -(bigSize * 0.18);

  const bigTop = Math.max(0, -smallTop);
  const markWidth = Math.max(bigSize, smallLeft + smallSize);
  const markHeight = bigSize + Math.max(0, -smallTop);

  const cornerBig = `${bigSize / 2}px ${bigSize / 2}px ${bigSize / 2}px ${bigSize * 0.1}px`;
  const cornerSmall = `${smallSize / 2}px ${smallSize / 2}px ${smallSize / 2}px ${smallSize * 0.1}px`;

  const mark = (
    <span style={{ position: 'relative', display: 'inline-block', width: markWidth, height: markHeight, flexShrink: 0 }}>
      <span
        style={{
          position: 'absolute',
          left: 0,
          top: bigTop,
          width: bigSize,
          height: bigSize,
          borderRadius: cornerBig,
          background: variant === 'tile' ? 'var(--paper)' : 'var(--plum)',
        }}
      />
      <span
        style={{
          position: 'absolute',
          left: smallLeft,
          top: bigTop + smallTop,
          width: smallSize,
          height: smallSize,
          borderRadius: cornerSmall,
          background: 'var(--plum-tint)',
          mixBlendMode: variant === 'tile' ? 'normal' : 'multiply',
        }}
      />
    </span>
  );

  if (variant === 'tile') {
    return (
      <span
        style={{
          display: 'inline-flex',
          alignItems: 'center',
          justifyContent: 'center',
          width: tileSize,
          height: tileSize,
          borderRadius: 9,
          background: 'var(--plum)',
          flexShrink: 0,
        }}
      >
        {mark}
      </span>
    );
  }

  return mark;
}
