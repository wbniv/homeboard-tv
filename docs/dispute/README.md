# Lazada dispute and reusable TV tester

## Dispute response

On 3 December 2026, Will confirmed that he had responded to Lazada.
Await Lazada’s response/outcome. The exact submitted message, attachments and
submission receipt are not recorded here; this confirmation does not establish
which individual camera files were included.

The [English/Thai placard](lazada-placard.pdf) directs the reviewer to the seller
chat for evidence and additional photos/videos. [Editable HTML](lazada-placard.html)
and [PNG](lazada-placard.png) are retained alongside it.

## Credit-card dispute preparation

The [combined evidence packet](credit-card/output/dispute-evidence-packet.pdf)
leads with the explicit **Native 4K 90 Hz** advertisement and its translation,
then includes the earlier listing research, all 35 archived advertising images,
the chat completeness review and the full English buyer/seller transcript.
The [future response letter](credit-card/output/card-response-draft.pdf) cites
the advertisement against the seller's later 1366×768 native-resolution statement.
It remains a preparation draft; nothing has been submitted to the card company.

The [paired transcript](credit-card/output/seller-chat-transcript.pdf) covers
200 buyer/seller messages and attachments. It repeats English messages,
translates Thai and marks date transitions, including inferred dates and the
undated opening. Platform notices, menus and rating prompts are omitted.
[Transcript only](credit-card/output/seller-chat-transcript-text.pdf) ·
[File index](credit-card/output/index.html) ·
[Originals and preparation record](credit-card/output/README.txt).

The [compact English-only transcript](credit-card/output/seller-chat-transcript-compact.pdf)
contains 199 messages in six pages, without screenshots or columns; the promotional
welcome (M017) is omitted from this reading copy. It is
also section D, pages 74–79, of the combined evidence packet; the earlier exhibit
page references are unchanged. [Plain text](credit-card/output/seller-chat-transcript-compact.txt).

The beginning and two joins remain unverified: 26 November's midday exchange
to 17:03, and 27 November's ending to 1 December at 08:40. The
[capture guide](credit-card/output/capture-gaps.pdf) shows the boundaries to
check. Original screenshots, the listing archive, source hashes, message maps
and reproduction scripts are preserved under `credit-card/`.

The current documents were rendered and checked in containers. To regenerate
the transcript and combined packet on this workstation, mount `credit-card/`
at `/case` in the existing `suwan-condo-pdf:local` document container, install
its pinned `requirements.txt` into the ignored `/case/python-tools` directory,
set `PYTHONPATH=/case/python-tools`, mount the DejaVu fonts at `/fonts`, and run
`python3 /case/build-transcript.py`. The archived listing PDF is retained as an
input; its original HTML, Markdown, image URLs and images are preserved too.
Downloaded libraries, Erawan job state, OCR scratch files and temporary
authentication configuration are excluded from Git.

## Ongoing use

Will intends to take the standalone 4K tester to shops while searching for an
actual 4K TV to use as a dashboard. Keep it useful independently of this dispute.
Its compact matrix, readable API details and fine stripe patterns support that
comparison without operator-entered identities or a manufactured panel verdict.

Use a 4K-capable source, or run the tester directly on a compatible Android TV.
Cast1 is a Chromecast HD and cannot provide a 4K output. API modes describe the
source and connection; inspect the fine patterns at native output to assess
physical detail, keeping uncertain results explicit. A reported 4K mode alone
does not prove that the physical panel has 3840 × 2160 pixels.

[Tester plan](../plans/2026-12-03-4k-tester-mode-matrix.md) ·
[Current acceptance](../testing/2026-12-03-4k-tester-failure-and-parity.md).
