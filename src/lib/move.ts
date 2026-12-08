export function moveItem<T>(items: T[], from: number, to: number): T[] {
  if (
    from === to ||
    from < 0 ||
    to < 0 ||
    from >= items.length ||
    to >= items.length
  ) {
    return items;
  }
  const next = items.slice();
  const [item] = next.splice(from, 1);
  if (item === undefined) return items;
  next.splice(to, 0, item);
  return next;
}

export function swapItem<T>(items: T[], left: number, right: number): T[] {
  if (
    left === right ||
    left < 0 ||
    right < 0 ||
    left >= items.length ||
    right >= items.length
  ) {
    return items;
  }
  const next = items.slice();
  const a = next[left];
  const b = next[right];
  if (a === undefined || b === undefined) return items;
  next[left] = b;
  next[right] = a;
  return next;
}
