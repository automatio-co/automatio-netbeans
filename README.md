# Automatio AI Agent for NetBeans

Give an AI agent a task without leaving Apache NetBeans. It works on its own at [automatio.ai](https://automatio.ai), and the result opens in an editor.

![The task list and a result (sample data)](docs/result.png)

## Install

In NetBeans, open **Tools, Plugins**. When the plugin is in the list of **Available Plugins**, tick **Automatio AI Agent** there and press **Install**.

To install it by hand, download the `.nbm` file from the [latest release](https://github.com/automatio-co/automatio-netbeans/releases/latest), then open **Tools, Plugins, Downloaded** and press **Add Plugins**. NetBeans says that the file is not signed.

It needs Apache NetBeans 25 or newer.

## What you can do

The commands are in **Tools, Automatio**. Or press Ctrl+I and type the name of one.

| Command | What it does |
| --- | --- |
| **Run Automatio Task** | Opens the Automatio window. Type what you want in plain words and press **Run Task**. The agent does not see your files. |
| **Run Automatio Task with Selection** | Starts a task about the selected text. Also in the context menu of the editor. |
| **Read Web Page with Automatio** | Opens the main text of a public page as Markdown. |
| **Search the Web with Automatio** | Opens the results as Markdown, with links. |

An example: select an error message, choose **Run Automatio Task with Selection**, and type `Find out what causes this and how others solved it, with links`.

The window keeps the last 50 tasks with their state. Double-click one to open its result. A task goes on when you close NetBeans.

## Set up

1. Sign up at [automatio.ai](https://automatio.ai). It is free to start: 1,000 credits, no card.
2. Open [Integrations, API Keys](https://automatio.ai/integrations?tab=api-keys) and generate a key. Tick **Agent runs** for tasks, and **Data tools** for search and pages. **Max credits per job** limits what one task can spend.
3. Press the key button in the window and paste the key.

A task costs what it uses. Paid plans start at $18 a month: [prices](https://automatio.ai/pricing).

## Limits

- The result is written by an AI and can be wrong or incomplete. Check it before you rely on it.
- A running task cannot be stopped from NetBeans. Stop it in your chats at [automatio.ai](https://automatio.ai).
- A task holds up to 25,000 characters, the selection included.

## Your data

- The plugin talks to one service, `https://automatio.ai`: your API key with the task, search or address you gave. **Run Automatio Task with Selection** also sends the selected text and the name of its file. While a task runs, the plugin asks how it is doing.
- Tasks and results stay in your Automatio account until you delete them: [privacy policy](https://automatio.ai/privacy), [terms](https://automatio.ai/terms-of-service).
- The key is in the keyring of your computer, through NetBeans. The list of tasks, in your NetBeans user folder, holds the first words you typed. The results, pages and searches you open are files in the NetBeans cache folder.
- The plugin has no telemetry.

## Help

Write to [support@automatio.ai](mailto:support@automatio.ai) or open an issue here. The API is described at [automatio.ai/api-docs](https://automatio.ai/api-docs).

Build it yourself with Maven and Java 21: `mvn verify` makes the `.nbm` file in `target`. On every push, GitHub Actions also puts it in the real NetBeans 25 and 32 and works through it there (`e2e/run.sh`). MIT license.
