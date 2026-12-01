import { Component } from '@angular/core';
import { CmmTypepographyModule } from '@cdtnn-core/ui';

@Component({
  selector: 'app-typography',
  imports: [CmmTypepographyModule],
  templateUrl: './typography.component.html',
})
export class TypographyComponent {
  onCopy(copiedText: string) {
    console.log('Copied:', copiedText);
    // Show notification, analytics, etc.
  }

  isEditMode = true;
  canEdit = true;
  saveContent(updatedContent: string) {
    console.log('Content saved:', updatedContent);
  }
  onEdit(updatedText: string) {
    console.log('Edited text:', updatedText);
  }
  onEllipsisChange(isEllipsis: boolean) {
    console.log('Is truncated:', isEllipsis);
    // Track analytics, show indicators, etc.
  }
  onTitleChange(newTitle: string) {
    console.log('New title:', newTitle);
    // Save to backend, etc.
  }

  onContentChange(newContent: string) {
    console.log('New content:', newContent);
  }

}
