#!/bin/bash
echo "Running initialization script..."

npx husky init

echo "npm run lint" > .husky/pre-commit

echo "Making pre-commit hook executable..."
chmod +x .husky/pre-commit

echo "npx --no-install commitlint --edit \$1" > .husky/commit-msg
chmod +x .husky/commit-msg


echo "Initialization complete."