import { inject, Injectable, PLATFORM_ID } from '@angular/core';
import type { StoreBase } from '../store.base';
import { isPlatformBrowser } from '@angular/common';

@Injectable({
  providedIn: 'root',
})
export class LocalStorageService implements StoreBase<Storage> {
  private readonly platform = inject(PLATFORM_ID);
  constructor() {
    this.setup();
  }
  storeType!: Storage; // local or session storage

  setup(type?: Storage): void {
    if (!isPlatformBrowser(this.platform)) {
      return;
    }
    // Initialize storage
    this.storeType = type || window.localStorage;
  }

  hasKey(key: string): boolean {
    if (!isPlatformBrowser(this.platform)) {
      return false;
    }
    return this.storeType.getItem(key) !== null;
  }

  get(key: string): unknown {
    if (!isPlatformBrowser(this.platform)) {
      return;
    }
    const value = this.storeType.getItem(key);
    try {
      return value ? JSON.parse(value) : null;
    } catch {
      return value;
    }
  }

  remove(key: string): void {
    if (!isPlatformBrowser(this.platform)) {
      return;
    }
    this.storeType.removeItem(key);
  }

  set(key: string, value: unknown): void {
    if (!isPlatformBrowser(this.platform)) {
      return;
    }
    if (value !== null && typeof value === 'object') {
      this.storeType.setItem(key, JSON.stringify(value));
    } else {
      this.storeType.setItem(key, value as string);
    }
  }

  clearAll(): void {
    if (!isPlatformBrowser(this.platform)) {
      return;
    }
    this.storeType.clear();
  }
}
