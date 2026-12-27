# Private test build notes

<!--
Private test notes: what's changed on dev since the last private test build (Build Private Test
App). Every change gets the same line here AND in TEST_NOTES.md. When the "What changed" box is
left empty, the private test build uses this list (headings with nothing under them are left out)
and then removes the lines it used, so the next one only shows what's new since. Typing in the box
uses the box instead and leaves this file alone.

How to write a change (the app shows it with a Simple / Advanced choice):
- **Short title.** What it means for the person using the app, in plain English.
  - Indented lines are the Advanced part: how it works, limits, what caused a bug.
Keep every item on one line.
-->

## Live TV

## Recordings

## Faster and lighter

## Sports

## Other
- **An add-on's error no longer replaces a show's page.** Opening a title could show a page called "Flix-Streams" with "404 - Not Found". The app now skips such an answer and takes the details from your next add-on, or from TMDB.
  - Some add-ons send their error in the shape of a title, so the app took it for the real details. If nobody else knows the title, you get the normal "couldn't load" message.
