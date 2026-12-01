/**
 * Layout utility functions for calculating dynamic heights
 */

/**
 * Calculate content height based on viewport and fixed elements
 * @param excludeSelectors - Array of CSS selectors for elements to exclude from height calculation
 * @returns Calculated height in pixels
 */
export function calculateContentHeight(excludeSelectors: string[] = []): number {
  const viewportHeight = window.innerHeight;
  let totalExcludedHeight = 0;

  excludeSelectors.forEach((selector) => {
    const element = document.querySelector(selector);
    if (element) {
      totalExcludedHeight += element.getBoundingClientRect().height;
    }
  });

  return viewportHeight - totalExcludedHeight;
}

/**
 * Calculate content height with additional padding/margin consideration
 * @param excludeSelectors - Array of CSS selectors for elements to exclude
 * @param additionalOffset - Additional offset to subtract (e.g., padding, margins)
 * @returns Calculated height in pixels
 */
export function calculateContentHeightWithOffset(excludeSelectors: string[] = [], additionalOffset = 0): number {
  return calculateContentHeight(excludeSelectors) - additionalOffset;
}

/**
 * Set element height dynamically
 * @param element - HTMLElement to set height on
 * @param height - Height in pixels
 */
export function setElementHeight(element: HTMLElement | null, height: number): void {
  if (element) {
    element.style.height = `${height}px`;
  }
}

/**
 * Calculate and set content height for an element
 * @param contentSelector - CSS selector for the content element
 * @param excludeSelectors - Array of CSS selectors for elements to exclude
 * @param additionalOffset - Additional offset to subtract
 */
export function applyDynamicHeight(
  contentSelector: string,
  excludeSelectors: string[] = [],
  additionalOffset = 0,
): void {
  const contentElement = document.querySelector(contentSelector) as HTMLElement;
  const calculatedHeight = calculateContentHeightWithOffset(excludeSelectors, additionalOffset);
  setElementHeight(contentElement, calculatedHeight);
}
