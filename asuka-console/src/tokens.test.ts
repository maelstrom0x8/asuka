import { describe, expect, it } from 'vitest';
import tokensCss from './tokens.css?raw';

describe('design tokens', () => {
  it('uses Titillium Web and Iosevka typography at weight 400', () => {
    expect(tokensCss).toContain('"Titillium Web"');
    expect(tokensCss).toContain('"Iosevka"');
    expect(tokensCss).toContain('font-weight: 400;');
  });

  it('locks dark mode polarity without light-mode fallback', () => {
    expect(tokensCss).toContain('color-scheme: dark;');
    expect(tokensCss).not.toContain('color-scheme: light dark;');
  });

  it('defines brand and status colors', () => {
    expect(tokensCss).toContain('#5bb561');
    expect(tokensCss).toContain('#ddf13e');
    expect(tokensCss).toContain('#081b33');
    expect(tokensCss).toContain('#d94436');
  });
});
