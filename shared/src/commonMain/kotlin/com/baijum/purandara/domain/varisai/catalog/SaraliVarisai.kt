package com.baijum.purandara.domain.varisai.catalog

/**
 * Sarali Varisai 1–31, in Mayamalavagowla. Traditional exercises.
 *
 * 1–16 are copied verbatim from the `varisai` blocks of the author's
 * Mayamalavagowla practice workbook so they can be compared line by line.
 *
 * 17 and 18 are the owner's guru's, as the owner supplied them on 2026-11-22
 * for the owner's Sarali varisai flyer (`carnatic-music/flyers/sarali-varisai`,
 * flyer nos. 14 and 16). A single source by the owner's decision: no published
 * source checked for the flyer has either. 17 begins like 12 (Suresh
 * Narayanan's no. 12) but goes on `R M | G R`. 18 is a pathantaram of 16
 * (Suresh Narayanan's no. 16): only the third line differs, `S′ N D P | S R | G M`
 * where 16 has `P D N S′ | M G | R S`. Both readings are kept.
 *
 * 19–31 are the rest of that flyer's exercises not already in the app, in
 * the flyer's order (its no. 36 is Madhya Sthayi 6), converted from its
 * `exercises.tex` by script. The same script reproduces, swara for swara, the
 * 22 flyer exercises the app already had: Sarali 1–18, the plain scale and
 * Madhya Sthayi 1–5. The flyer's README records each source; added at the
 * owner's request on 2026-11-23.
 *
 * | No. | Flyer | Sources |
 * |---|---|---|
 * | 19 | 17 | Shankaramurthy, *Karnataka Sangeetha Tarangini-1*, sarali 9; Anjali Sudheer 3 |
 * | 20 | 18 | Shankaramurthy sarali 10; Anjali Sudheer 4; VijayaDhwani 5 |
 * | 21 | 20 | sriku.org varisai 6 (single source) |
 * | 22 | 21 | eViolinGuru 13 (single source) |
 * | 23–26 | 22–25 | Shankaramurthy dhatu sarali 1–4 (single source; 23 is a symmetric relative of 11) |
 * | 27–31 | 26–30 | eViolinGuru 15–19 (single source) |
 *
 * The single-source ones are in by the owner's decision, as on the flyer. On
 * 2026-11-23 the online single sources were re-read directly and agree cell
 * for cell, octaves included: eViolinGuru 13 and 15–19 (case marks octave;
 * it has the middle G in 30's `S′ G M G` and the leaps in 31's
 * `S S′ N D` / `S′ S R G`) and sriku.org varisai 6. Shankaramurthy is
 * a scan read by eye for the flyer, not re-read here. The flyer asks for a
 * teacher's check of the octaves in 30 and 31 (its 29 and 30).
 *
 * Notation grammar: docs/plan.md, section 3.2.
 */
internal val SARALI_VARISAI_NOTATION: String = """
1
S R S R | S R | G M || S R G M | P D | N S′
S′ N S′ N | S′ N | D P || S′ N D P | M G | R S

2
S R G S | R G | S R || S R G M | P D | N S′
S′ N D S′ | N D | S′ N || S′ N D P | M G | R S

3
S R G M | S R | G M || S R G M | P D | N S′
S′ N D P | S′ N | D P || S′ N D P | M G | R S

4
S R G M | P , | S R || S R G M | P D | N S′
S′ N D P | M , | S′ N || S′ N D P | M G | R S

5
S R G M | P D | S R || S R G M | P D | N S′
S′ N D P | M G | S′ N || S′ N D P | M G | R S

6
S R G M | P D | N , || S R G M | P D | N S′
S′ N D P | M G | R , || S′ N D P | M G | R S

7
S R G M | P M | G R || S R G M | P D | N S′
S′ N D P | M P | D N || S′ N D P | M G | R S

8
S R G M | P M | D P || S R G M | P D | N S′
S′ N D P | M P | G M || S′ N D P | M G | R S

9
S R G M | R G | M P || S R G M | P D | N S′
S′ N D P | N D | P M || S′ N D P | M G | R S

10
S R G M | S M | G R || S R G M | P D | N S′
S′ N D P | S′ P | D N || S′ N D P | M G | R S

11
S G R M | G P | M G || S R G M | P D | N S′
S′ D N P | D M | P D || S′ N D P | M G | R S

12
S R S G | R G | M G || S R G M | P D | N S′
S′ N S′ D | N D | P D || S′ N D P | M G | R S

13
R S G R | M G | P M || S R G M | P D | N S′
N S′ D N | P D | M P || S′ N D P | M G | R S

14
G R S M | G R | P M || S R G M | P D | N S′
D N S′ P | D N | M P || S′ N D P | M G | R S

15
M G R S | P M | G R || S R G M | P D | N S′
P D N S′ | M P | D N || S′ N D P | M G | R S

16
S R G M | S′ N | D P || S R G M | P D | N S′
P D N S′ | M G | R S || S′ N D P | M G | R S

17
S R S G | R M | G R || S R G M | P D | N S′
S′ N S′ D | N P | D N || S′ N D P | M G | R S

18
S R G M | S′ N | D P || S R G M | P D | N S′
S′ N D P | S R | G M || S′ N D P | M G | R S

19
S R G M | S R | S R || S R G M | P D | N S′
S′ N D P | S′ N | S′ N || S′ N D P | M G | R S

20
S R G M | P , | P , || S R G M | P D | N S′
S′ N D P | M , | M , || S′ N D P | M G | R S

21
S R G M | P P | S R || S R G M | P D | N S′
S′ N D P | M M | S′ N || S′ N D P | M G | R S

22
S R S G | S M | S P || S R G M | P D | N S′
S′ N S′ D | S′ P | S′ M || S′ N D P | M G | R S

23
S R S G | S M | G R || S R G M | P D | N S′
S′ N S′ D | S′ P | D N || S′ N D P | M G | R S

24
S G R M | G P | M D || S R G M | P D | N S′
S′ D N P | D M | P G || S′ N D P | M G | R S

25
S M R P | G D | M N || S R G M | P D | N S′
S′ P N M | D G | P R || S′ N D P | M G | R S

26
S M R G | S R | G M || S R G M | P D | N S′
S′ P N D | S′ N | D P || S′ N D P | M G | R S

27
S M G R | S P | M G || S R G M | P D | N S′
S′ P D N | S′ M | P D || S′ N D P | M G | R S

28
S M G M | R G | S R || S R G M | P D | N S′
S′ P D P | N D | S′ N || S′ N D P | M G | R S

29
S P M P | G M | R G || S R G M | P D | N S′
S′ M P M | D P | N D || S′ N D P | M G | R S

30
S D P D | M P | G M || S R G M | P D | N S′
S′ G M G | P M | D P || S′ N D P | M G | R S

31
S S′ N D | P M | G R || S R G M | P D | N S′
S′ S R G | M P | D N || S′ N D P | M G | R S
""".trimIndent()
