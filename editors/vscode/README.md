# JSSR VS Code Extension (`jssr-vscode`)

Native VS Code extension for **JSSR (Java Server-Side Rendering)**. Provides automatic HTML/JSX syntax highlighting, JSSR control flow directive colorization, and code snippets inside Java 17 multiline text blocks (`"""..."""`).

---

## Features

- **Automatic Text Block Highlighting**: Automatically highlights HTML tags, CSS classes, and attributes inside Java 17 `"""..."""` text blocks.
- **Auto-Formatting / Prettifying**: Automatically indents and formats HTML tags and JSSR control directives (`@if`, `@for`, `@switch`, `@try`) on `Format Document` (`Shift+Alt+F`) or `editor.formatOnSave`.
- **Directive Colorization**: Highlights JSSR directives (`@if`, `@elseif`, `@else`, `@for`, `@switch`, `@case`, `@default`, `@try`, `@catch`, `@finally`, `@throw`, `@continue`, `@break`, `@end`).
- **Variable Placeholder Highlighting**: Colorizes `${variableName}` expressions inside templates.
- **Handy Code Snippets**:
  - `jssr-comp`: Create a new `JssrComponent` Record.
  - `j-if`: `@if (condition) ... @end`
  - `j-ifelse`: `@if (condition) ... @else ... @end`
  - `j-for`: `@for (item : collection) ... @else ... @end`
  - `j-switch`: `@switch (expr) ... @case (val) ... @end`
  - `j-try`: `@try ... @catch(err) ... @end`

---

## Component Styles and Example Templates

Text-block highlighting applies to both interface-based components and the 1.4.0
`@com.jssr.annotation.JssrComponent` records. See the [phone book](../../phonebook-app/README.md)
and [Java-only notes app](../../standalone-app/README.md) for annotated examples.
The declaration annotation does not register a package: use `@EnableJssr` once for
Spring, or `Jssr.registerPackage(...)` once for a non-Spring application.

The current `jssr-comp` snippet still emits the older `template()` method. Change it
to `public String render()` for the current component contract. For annotation-style
records, also replace `implements JssrComponent` with `@JssrComponent`, import it from
`com.jssr.annotation`, and remove `@Override` from `render()`.

The standalone example uses one HTML attribute per line. The formatter's output may
differ from that layout; review formatting changes and preserve textarea content.

## Installation Options

### Option 1: Direct Local Installation (Quickest)

Copy the `editors/vscode` directory to your local VS Code extensions folder:

```bash
# Linux / macOS
mkdir -p ~/.vscode/extensions/jssr-vscode-1.0.0
cp -r editors/vscode/* ~/.vscode/extensions/jssr-vscode-1.0.0/

# Windows PowerShell
New-Item -ItemType Directory -Path "$env:USERPROFILE\.vscode\extensions\jssr-vscode-1.0.0" -Force
Copy-Item -Path "editors\vscode\*" -Destination "$env:USERPROFILE\.vscode\extensions\jssr-vscode-1.0.0" -Recurse
```

Restart VS Code or run **Developer: Reload Window**.

### Option 2: Package `.vsix` file using `@vscode/vsce`

To build a standalone `.vsix` installer package:

```bash
cd editors/vscode
npx @vscode/vsce package
code --install-extension jssr-vscode-1.0.0.vsix
```

---

## License

[MIT](../../LICENSE)
