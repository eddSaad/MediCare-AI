/** Small line chart for a series of values (oldest first). */
export function Sparkline({ values, height = 56, label }: { values: number[]; height?: number; label: string }) {
  if (values.length === 0) return null;
  const width = 200;
  const pad = 4;
  const min = Math.min(...values);
  const span = Math.max(...values) - min || 1;
  const points = values.map((value, i) => [
    values.length === 1 ? width / 2 : (i * width) / (values.length - 1),
    pad + (height - 2 * pad) * (1 - (value - min) / span),
  ]);
  const line = points.map(([x, y]) => `${x},${y}`).join(" ");
  const [lastX, lastY] = points[points.length - 1];

  return (
    <svg className="spark" style={{ height }} viewBox={`0 0 ${width} ${height}`} preserveAspectRatio="none" role="img" aria-label={label}>
      <polygon className="spark-area" points={`0,${height} ${line} ${width},${height}`} />
      <polyline className="spark-line" points={line} />
      <circle className="spark-dot" cx={lastX} cy={lastY} r={3} />
    </svg>
  );
}
