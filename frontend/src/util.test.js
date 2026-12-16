import { describe, expect, it } from 'vitest';
import { hueFor, isBlurred, posterSpec, ratingFromClick, starString, wrapTitle } from './util.js';

describe('util', () => {
  it('formats half stars', () => {
    expect(starString(4.5)).toBe('★★★★½');
    expect(starString(3)).toBe('★★★');
    expect(starString(0.5)).toBe('½');
    expect(starString(null)).toBe('');
  });

  it('reads half-star clicks', () => {
    expect(ratingFromClick(0, 3, 24)).toBe(0.5);
    expect(ratingFromClick(0, 20, 24)).toBe(1);
    expect(ratingFromClick(4, 5, 24)).toBe(4.5);
    expect(ratingFromClick(4, 22, 24)).toBe(5);
  });

  it('gives the same poster hue for the same title', () => {
    expect(hueFor('Inception')).toBe(hueFor('Inception'));
    expect(hueFor('Inception')).not.toBe(hueFor('Parasite'));
    expect(hueFor('x')).toBeLessThan(360);
  });

  it('blurs spoilers only for people who have not seen the film', () => {
    const e = { spoiler: true, userId: 1, viewerWatched: false };
    expect(isBlurred(e, { id: 2 })).toBe(true);
    expect(isBlurred(e, null)).toBe(true);
    expect(isBlurred(e, { id: 1 })).toBe(false);
    expect(isBlurred({ ...e, viewerWatched: true }, { id: 2 })).toBe(false);
    expect(isBlurred({ ...e, spoiler: false }, { id: 2 })).toBe(false);
  });

  it('builds the same poster art for the same title and wraps long titles', () => {
    expect(posterSpec('Inception')).toEqual(posterSpec('Inception'));
    const w = wrapTitle('The Shawshank Redemption');
    expect(w.lines.length).toBeGreaterThan(1);
    expect(w.lines.every((l) => l.length <= 11)).toBe(true);
    expect(w.size).toBeGreaterThanOrEqual(22);
    expect(posterSpec('Parasite').template).toBeLessThan(8);
  });
});
