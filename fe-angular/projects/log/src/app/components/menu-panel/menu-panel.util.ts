// [VENDORED tu base code doi tac] src/app/components/menu-panel/menu-panel.util.ts @ commit 2bf9f1e, copy 2026-08-21
// KHONG sua tay o day. Doi tac sua ban goc -> so bang:
//   git diff 2bf9f1e -- src/app/components/menu-panel/menu-panel.util.ts
import { MenuItem } from 'primeng/api';

/**
 * Utility class for handling menu panel operations.
 * with active attribute that means the item is currently selected. (only one leaf item can be active at a time
 * and top-level items cannot be active)
 *
 * with attribute "choosed" that means the top-level item has at least one active child.
 * */
export class MenuPanelUtil {
  /**
   * Handle activation of a menu item within the component's menu tree.
   *
   * Sets the "active" flag only for the provided item when it is a leaf node
   * (i.e., it has no children) and is not a top-level (level === 1) item.
   * If the provided item is top-level or has children, the method returns
   * early and does not clear or change active states of other leaf items.
   *
   * The method performs a traversal of this.items, mutating each MenuItem's
   * "active" property and rebuilding child arrays as needed. When the target
   * leaf item is found, it is recorded and assigned to this.activeItem;
   * otherwise this.activeItem becomes null.
   *
   * Side effects:
   * - Mutates this.items and nested MenuItem objects.
   * - Updates this.activeItem to the found leaf MenuItem or null.
   *
   * Complexity: O(n) where n is the total number of menu nodes.
   *
   * @param item - The MenuItem to activate. Only leaf items (no children)
   *               and non top-level items are eligible for activation.
   * @returns void
   */
  static handleActiveItemWithSingleChoose(item: MenuItem, items: MenuItem[]): void | MenuItem | null {
    if (item && (item.items?.length || item['level'] === 1)) {
      return;
    }

    // nếu item có children thì không clear active của các leaf khác
    if (item.items?.length) {
      return;
    }
    let Items = items;
    const Item = item;
    let found: MenuItem | null = null;

    const walk = (items: MenuItem[]): MenuItem[] => {
      return items.map((menuItem) => {
        const hasChildren = !!menuItem.items?.length;
        menuItem['active'] = menuItem === item && !hasChildren;
        if (menuItem['active']) {
          found = menuItem;
        }
        if (menuItem.items) {
          menuItem.items = walk(menuItem.items);
        }
        return menuItem;
      });
    };

    Items = walk(Items || []);
    const parent = MenuPanelUtil.findRootActive(Item, Items);
    if (parent) {
      parent['choosed'] = true;
    }
    return found;
  }

  /**
   * Finds the root parent of a menu item and marks it as chosen while clearing the 'choosed' flag from other root items.
   *
   * This method traverses the menu tree to find the root-level parent of a given menu item,
   * then clears the 'choosed' property from all other menu items except the found parent.
   *
   * @param item - The target menu item whose root parent needs to be found
   * @param items - The array of top-level menu items to search through
   * @returns The root parent MenuItem if found, or null if the item has no parent (is already a root item)
   *
   * @example
   * ```typescript
   * const rootParent = MenuPanelUtil.findRootActive(selectedItem, menuItems);
   * if (rootParent) {
   *   console.log('Root parent found:', rootParent);
   * }
   * ```
   */
  static findRootActive(item: MenuItem, items: MenuItem[]): MenuItem | null {
    let parent: MenuItem | null = null;
    const Item = item;
    const Items = items;
    const clearRootChoosed = (menuItems: MenuItem[], latestChoosed: MenuItem | null) => {
      for (const menuItem of menuItems) {
        if (latestChoosed !== menuItem) {
          menuItem['choosed'] = false;
        }
        if (menuItem.items) {
          clearRootChoosed(menuItem.items, latestChoosed);
        }
      }
    };
    const findParent = (target: MenuItem, menuItems: MenuItem[], currentParent: MenuItem | null): MenuItem | null => {
      for (const menuItem of menuItems) {
        if (menuItem === target) {
          return currentParent;
        }
        if (menuItem?.items) {
          const result = findParent(target, menuItem.items, menuItem);
          if (result) {
            return result;
          }
        }
      }

      return null;
    };

    parent = findParent(Item, Items, null);
    // reset other root choosed
    clearRootChoosed(Items, parent);
    return parent;
  }
}
