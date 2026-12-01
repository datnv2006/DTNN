import { NgTemplateOutlet } from '@angular/common';
import { Component, EventEmitter, Input, OnChanges, Output, signal, SimpleChanges } from '@angular/core';
import { AbstractControl, FormControl, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { CmmButtonComponent, CmmInputText, ValidationDirective } from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import type { ThreadGroupDialogMode, ThreadGroupNode, ThreadGroupSaveRequest } from '../../dto/thread-management.dto';

const NO_WHITESPACE = (control: AbstractControl): ValidationErrors | null => {
  const value = control.value;
  return typeof value === 'string' && value.trim().length > 0 ? null : { whitespace: true };
};

@Component({
  selector: 'cdtnn-thread-group-tree',
  standalone: true,
  imports: [NgTemplateOutlet, ReactiveFormsModule, TranslatePipe, CmmButtonComponent, CmmInputText, ValidationDirective],
  templateUrl: './thread-group-tree.component.html',
  styleUrl: './thread-group-tree.component.scss',
})
export class ThreadGroupTreeComponent implements OnChanges {
  @Input() nodes: ThreadGroupNode[] = [];
  @Input() selectedNodeId: string | null = null;

  @Output() readonly nodeSelected = new EventEmitter<ThreadGroupNode>();
  @Output() readonly saveRequested = new EventEmitter<ThreadGroupSaveRequest>();
  @Output() readonly deleteRequested = new EventEmitter<ThreadGroupNode>();

  private readonly expandedIds = new Set<string>();
  readonly editingNodeId = signal<string | null>(null);
  readonly editingMode = signal<ThreadGroupDialogMode | null>(null);
  readonly nameControl = new FormControl('', {
    nonNullable: true,
    validators: [Validators.required, NO_WHITESPACE],
  });

  ngOnChanges(changes: SimpleChanges): void {
    const { nodes, selectedNodeId } = changes;
    if (nodes) {
      this.expandedIds.clear();
      this.expandInitialLevels(this.nodes, 0);
      this.cancelEditing();
    }
    if (selectedNodeId && this.selectedNodeId) {
      this.expandPathToSelected(this.nodes, this.selectedNodeId);
    }
  }

  hasChildren(node: ThreadGroupNode): boolean {
    return (node.children?.length ?? 0) > 0;
  }

  isExpanded(node: ThreadGroupNode): boolean {
    return this.expandedIds.has(node.id);
  }

  toggleNode(event: Event, node: ThreadGroupNode): void {
    event.stopPropagation();
    if (this.expandedIds.has(node.id)) {
      this.expandedIds.delete(node.id);
    } else {
      this.expandedIds.add(node.id);
    }
  }

  selectNode(node: ThreadGroupNode): void {
    this.nodeSelected.emit(node);
  }

  startAdd(node: ThreadGroupNode, event: Event): void {
    event.stopPropagation();
    this.nodeSelected.emit(node);
    this.expandedIds.add(node.id);
    this.editingNodeId.set(node.id);
    this.editingMode.set('create');
    this.nameControl.reset('');
  }

  startEdit(node: ThreadGroupNode, event: Event): void {
    event.stopPropagation();
    this.nodeSelected.emit(node);
    this.editingNodeId.set(node.id);
    this.editingMode.set('edit');
    this.nameControl.reset(node.name);
  }

  submitEditing(event: Event, node: ThreadGroupNode): void {
    event.preventDefault();
    event.stopPropagation();
    this.nameControl.markAsTouched();
    const mode = this.editingMode();
    const name = this.nameControl.value.trim();
    if (!mode || this.nameControl.invalid || !name) {
      return;
    }
    this.saveRequested.emit({ mode, node, name });
  }

  cancelEditing(event?: Event): void {
    event?.stopPropagation();
    this.editingNodeId.set(null);
    this.editingMode.set(null);
    this.nameControl.reset('');
  }

  isEditing(node: ThreadGroupNode): boolean {
    return this.editingNodeId() === node.id;
  }

  isEditingAnyNode(): boolean {
    return this.editingNodeId() !== null;
  }

  requestDelete(node: ThreadGroupNode, event: Event): void {
    event.stopPropagation();
    this.deleteRequested.emit(node);
  }

  private expandInitialLevels(nodes: ThreadGroupNode[], level: number): void {
    for (const node of nodes) {
      if (level <= 1 && this.hasChildren(node)) {
        this.expandedIds.add(node.id);
      }
      this.expandInitialLevels(node.children ?? [], level + 1);
    }
  }

  private expandPathToSelected(nodes: ThreadGroupNode[], selectedId: string): boolean {
    for (const node of nodes) {
      if (node.id === selectedId) {
        return true;
      }
      if (this.expandPathToSelected(node.children ?? [], selectedId)) {
        this.expandedIds.add(node.id);
        return true;
      }
    }
    return false;
  }
}
