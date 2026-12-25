# deckard

<!-- shot: two real reads in Chrome, emulator on API 37, composited on the wave gradient — a machine-written post on the left, the start of the 2019 retrofit-review post on the right with him tapped, both judged by pangram-4 -->
<img src="assets/hero.png" width="900" alt="One of these was written by a person. You don't see that often.">

An Android app that judges whether what is on your screen was written by a machine. A wizard sits
in an overlay above every other app; summon him and he reads the current screen and goes over it with
a red pencil.

Android 11+. Not on Play, so you build it yourself.

## What you need

Two API keys of your own, pasted into the app. He works on your accounts and they bill you directly:

- A [Pangram key](https://www.pangram.com/apikey). Pangram judges the text, and he will not start
  without it.
- A [Claude key](https://platform.claude.com/keys/api-keys). Claude Haiku finds the text among
  everything else on the screen. Reddit, LinkedIn, X, Gmail and YouTube videos work without it. It has to be an API key,
  a Claude subscription does not count. If you'd rather not use Claude, see [another AI](#another-ai).

A key is checked before it is saved. They are kept encrypted on the phone and out of its backups, and
each goes only to the service it is for.

Two permissions, both granted from the setup screen: draw over other apps, and the accessibility
service that does the reading. He will not start without those either.

<!-- shot: MainActivity with both permissions granted and a Pangram key in, before Start Deckard, emulator on API 37, cropped below the card -->
<img src="assets/screenshots/setup.png" width="340" alt="what he needs before he will get out of bed">

## Install

```bash
./gradlew :app:installDebug
```

Open the app, work through the setup screen, then hit Start Deckard. His hat appears on the left
edge and stays there, also after a restart, until you hit Stop Deckard.

Pangram bills about 5¢ per 100 words, so for poking around there is a flag that gives a canned
verdict instead of calling out. It needs no Pangram key either:

```bash
./gradlew :app:installDebug -PmockVerdict=mixed   # or ai, assisted, human
```

## Using him

| Do | He |
|---|---|
| Double tap his hat | finds the post in the middle of the screen and judges it, all of it, even when the feed cuts it short or it goes on past the edges of the screen |
| Hold his hat, then circle a text or just tap it | judges that one instead. All of it, not only the words inside the circle. You can draw without lifting your finger from the hat |
| Share text to Deckard from any app | judges what you shared |
| Tap him, or the word he wrote | says how much of it a person wrote and how sure Pangram is, with a link to the full analysis |
| Scroll, or tap **Off you go** | leaves, and takes his marks with him |

The verdict is three ways rather than two: **Slop**, **Mixed** or **Human**. Mixed is the one worth
having — a paragraph someone wrote and a model tidied up is neither of the other two, and calling it
either is a lie. He crosses out the part a machine wrote, ticks the part a person wrote, and puts a wavy
line next to what they wrote together.

<!-- shot: a real read of a page whose first paragraph is hand-written and the other two generated, in Chrome, emulator on API 37, judged by pangram-4 -->
<img src="assets/screenshots/verdict-mixed.png" width="340" alt="Part man, part slop.">

## Another AI

Claude is the default, not a requirement. Anything that takes questions the way OpenAI does can find the
post instead: OpenAI, Google, OpenRouter, Mistral, Groq, DeepSeek, or a model on your own computer with
Ollama or LM Studio. Pangram still does the judging.

Go to **Your keys**, then **Another AI**, and give him an address, a model and a key if it wants one. He
has it find a post on a made-up screen first, and only saves it if it gets that right.

This is new. It has been tried with a stand-in and with Claude behind the same kind of address, and not
yet with any of the names above.

An address without `https://` only works on the network the phone is on. Ollama listens to nobody but its
own computer until you start it with `OLLAMA_HOST=0.0.0.0`, and LM Studio has a switch for it, "Serve on
Local Network".

To see how good a model is at it, there is a script that runs it over a folder of saved screens. The
screens are other people's posts, so you have to bring your own:

```bash
scripts/check-picker --address localhost:11434 --model <name> --at-once 1
```

## What leaves the phone

Nothing, until you ask. Then:

- The text on the screen goes to Claude, or to the AI you picked in its place, which says which of it is
  the post. Of an email it gets the part past the edges of the screen as well. A long piece is cut down to how it starts and ends.
- The whole post goes to Pangram. Pangram makes a page of every check, and anyone with the link can open
  it. Tap him and then **Full analysis**, and it takes you there.

- Of a YouTube video what is said in it goes to Pangram, and nothing goes to Claude.

What you are typing is never read, and neither are passwords. He talks to nobody else.

He has rules of his own for Reddit, LinkedIn, X and Gmail. Pick **Rules only** in the settings and nothing
from those four goes to Claude, and he answers a second sooner. Any other app needs Claude, or the AI in
its place, either way.

**Claude, take the wheel** is the other way round: no rules anywhere, so those four are read like any other
app, and Claude gets the start and end of every text on the screen there too, your inbox if that is what is
open. On 123 saved screens of Reddit and LinkedIn, asked three times about each, it was right 92% of the time,
where the rules are right on all of them. Claude gets to think in this mode, which takes two or three seconds and now
and then five. Of a long Reddit post he judges only the part on the screen.

## YouTube

On YouTube he judges what is said in a video. Open one, and double tap his hat while the title is on the
screen. He opens the transcript, reads all of it, closes it again and marks the title. The video goes on
playing meanwhile. An 18 minute video takes him about 20 seconds, and before Android 14 you can watch him do it.

- Ten minutes of talking are about 1,500 words, so that is about 75¢ with Pangram. The limit below goes for videos too.
- A video without a transcript he can't judge, and he says so. In Shorts and in full screen there is none to open.
- YouTube writes most transcripts itself and mishears a word now and then. Six of them were tried on Pangram, some
  written by AI and some by people, and it got all six right. That is not many.
- YouTube's terms forbid automated access such as robots and scrapers. He works the buttons for you, one
  video at a time and only when you ask, the way a screen reader would. The terms don't say what they make of that.

## Notes and limits

Under 50 words he will not guess. That is Pangram's own floor.

A double tap is about the post in the middle of the screen. For any other one, scroll it there, or hold his
hat and circle it. Going back or tapping the hat again calls that off.

Chrome does not say where its lines are. He works it out from the size of the paragraph, so in a mixed
post there a mark can be a line off.

A long post on Reddit he has to scroll through, and he puts it back where it was. That takes a few
seconds, and before Android 14 you can watch him do it. From Android 14 on he lays a picture of the app
over it meanwhile, and that never leaves the phone. Somewhere past 5,000 words he may give up and judge
the part you can see.

X cuts a long post short. He follows its **Show more** link for you and leaves the post open. Once a post is on a page
of its own, X only says what is in it to a screen reader. So he switches Android's explore by touch on, which is what
screen readers use, and off again some 0.2 seconds later. That happens on such a page and nowhere else, and only when you
call him. Some posts X translates by itself, and then the translation is what he judges.

Of anything over 5,000 words he checks only the start, so one text costs $2.50 at most. The limit is
yours to pick in the settings, up to none at all.
