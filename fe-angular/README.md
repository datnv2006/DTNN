# Repository CDTNN Web Common

> Base Library Web CDTNN (Angular 19, PrimeNG, TailwindCSS)

## 📌 Prerequisites
- Node.js version: **22**
- Package Manager: **PNPM**

## 🚀 Getting Started

1. **Install PNPM globally** (if not already installed):
   ```bash
   npm install -g pnpm
   ```

2. **Initialize Git** (if cloning for the first time):
   ```bash
   git init
   ```

3. **Install Dependencies & Prepare Husky**:
   ```bash
   pnpm install
   npm run prepare:base
   ```

4. **Start the Development Server**:
   ```bash
   pnpm start
   ```

## 💡 Important Notes

- **Update Core Libraries**: For subsequent installs, make sure to update the `@cdtnn-core` packages to the latest version to avoid local cache issues and get the latest changes:
  ```bash
  pnpm up "@cdtnn-core/*" --latest
  ```
- **Read the Documentation First**: Please carefully read the documentation before asking questions to the team!

## 📂 Documentation & Examples

Refer to the following folders and links for common implementations:
- **Dynamic Form**: `docs/dyanmic-form-examples`
- **Validation Common**: `docs/validation examples`
- **Typography Common**: `docs/Typography examples`
- **Authorization (@cdtnn-core/common)**: Refer to the IAM FE repository: [IAM FE GitLab](https://gitlab.viettelsoftware.com/buvt/cds04/iam/iam-fe)

## 🛠 Scripts Available

- `pnpm start` - Starts the development server (`ng serve`).
- `pnpm run serve:demo` - Starts the demo app on port 4201.
- `pnpm run build:prd` - Builds the application for production.
- `pnpm run lint` - Runs Biome linter.
- `pnpm run lint-fix` - Fixes linting errors automatically.
- `pnpm run format` - Formats code using Biome.
- `pnpm run test` - Runs unit tests via Karma.

## 📝 Commit Message Guidelines

This repository follows Conventional Commits. Use the following formats:

- `feat:` Add new feature (e.g., `feat: Add user authentication module Fixes #456`)
- `fix:` Resolve bugs (e.g., `fix: Resolve login validation error Fixes #123`)
- `docs:` Update documentation
- `style:` Format code according to formatting rules
- `refactor:` Simplify or restructure logic without changing behavior
- `test:` Add or update unit tests
- `chore:` Update dependencies or minor configurations

## 👨‍💻 Author Info
- **Email**: ThanhVX5@viettelsoftware.com / devxuanthanhvu0503@gmail.com
- **Web Preview**: [https://theme.work-challenge.org](https://theme.work-challenge.org)