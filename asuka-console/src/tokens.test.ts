import { describe, expect, it } from 'vitest';
import tokensCss from './tokens.css?raw';

describe('design tokens', () => {
  it('uses Titillium Web and Iosevka typography', () => {
    expect(tokensCss).toContain('"Titillium Web"');
    expect(tokensCss).toContain('"Iosevka"');
  });

  it('defines system-driven light and dark scheme without manual theme toggle', () => {
    expect(tokensCss).toContain('color-scheme: light dark;');
    expect(tokensCss).toContain('@media (prefers-color-scheme: dark)');
  });

  it('defines brand and status colors', () => {
    expect(tokensCss).toContain('#5bb561');
    expect(tokensCss).toContain('#ddf13e');
    expect(tokensCss).toContain('#081b33');
    expect(tokensCss).toContain('#d94436');
  });
});
