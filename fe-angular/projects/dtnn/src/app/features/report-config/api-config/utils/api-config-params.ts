const skipQuotedString = (contents: string, start: number): number => {
  let index = start + 1;
  while (index < contents.length) {
    if (contents[index] !== "'") {
      index++;
    } else if (contents[index + 1] === "'") {
      index += 2;
    } else {
      return index + 1;
    }
  }
  return index;
};

const skipLineComment = (contents: string, start: number): number => {
  let index = start + 2;
  while (index < contents.length && contents[index] !== '\n' && contents[index] !== '\r') {
    index++;
  }
  return index;
};

const skipBlockComment = (contents: string, start: number): number => {
  const commentEnd = contents.indexOf('*/', start + 2);
  return commentEnd === -1 ? contents.length : commentEnd + 2;
};

export const extractSqlBindParams = (contents: string): string[] => {
  const found = new Set<string>();
  let index = 0;

  while (index < contents.length) {
    if (contents[index] === "'") {
      index = skipQuotedString(contents, index);
      continue;
    }

    if (contents[index] === '-' && contents[index + 1] === '-') {
      index = skipLineComment(contents, index);
      continue;
    }

    if (contents[index] === '/' && contents[index + 1] === '*') {
      index = skipBlockComment(contents, index);
      continue;
    }

    if (contents[index] === ':') {
      const match = /^\w+/.exec(contents.slice(index + 1));
      if (match) {
        found.add(match[0]);
        index += match[0].length + 1;
        continue;
      }
    }

    index++;
  }

  return [...found];
};
