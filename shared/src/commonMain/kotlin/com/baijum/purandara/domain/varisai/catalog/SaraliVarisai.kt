package com.baijum.purandara.domain.varisai.catalog

/**
 * Sarali Varisai 1–32, in Mayamalavagowla. Traditional exercises.
 *
 * Exercises 1–17 follow the first 18 exercises of the owner's Sarali varisai
 * flyer (`carnatic-music/flyers/sarali-varisai`), minus the flyer's no. 18
 * (the study book's §7.4 no. 10 = Madhya Sthayi 1, already in the app as
 * such). The flyer's no. 7 (the plain ascending/descending scale, study
 * book §7.4 no. 1, written out twice to give the standard four-avarta shape)
 * also appears as a separate exercise in the app's Plain Scale set.
 *
 * The flyer's first 16 exercises follow the order assigned by the owner's
 * guru, as the owner clarified on 2026-11-27 (see the flyer's README). The
 * guru's exercises are nos. 14–16 (app nos. 14, 16 and the third at flyer
 * position 15, app 15): a single source by the owner's decision. 14 begins
 * like 31 (Suresh Narayanan's no. 12) but goes on `R M | G R`. 16 is a
 * pathantaram of 32 (Suresh Narayanan's no. 16): only the third avarta
 * differs, `S′ N D P | S R | G M` where 32 has `P D N S′ | M G | R S`.
 * Both readings are kept.
 *
 * | App | Flyer | Sources |
 * |---|---|---|
 * | 1 | 1 | Study book §7.4 no. 2 |
 * | 2 | 2 | Study book §7.4 no. 3 |
 * | 3 | 3 | Study book §7.4 no. 4 |
 * | 4 | 4 | Study book §7.4 no. 5 |
 * | 5 | 5 | Study book §7.4 no. 6 |
 * | 6 | 6 | Study book §7.4 no. 7 |
 * | 7 | 7 | Study book §7.4 no. 1 (plain scale, written out twice) |
 * | 8 | 8 | Study book §7.4 no. 8 |
 * | 9 | 9 | NIOS Practical Book 2 §1.1.10; Shankaramurthy sarali 12; eViolinGuru 9; Anjali Sudheer 8; VijayaDhwani 12 |
 * | 10 | 10 | Study book §7.4 no. 9 |
 * | 11 | 11 | inisai extra 1; eViolinGuru 10 |
 * | 12 | 12 | inisai extra 2; eViolinGuru 11 |
 * | 13 | 13 | inisai extra 3; eViolinGuru 12 |
 * | 14 | 14 | The owner's guru |
 * | 15 | 15 | The owner's guru; same swaras as eViolinGuru 14 |
 * | 16 | 16 | The owner's guru (lines 1, 2 and 4 match no. 32) |
 * | 17 | 17 | Shankaramurthy sarali 11; Anjali Sudheer 9; VijayaDhwani 11 |
 *
 * 18–30 are the rest of the flyer's exercises not already in the app, in
 * the flyer's order (flyer nos. 19–31), converted from its `exercises.tex`
 * by script. The same script reproduces, swara for swara, the exercises the
 * app already had. The flyer's README records each source; added at the
 * owner's request on 2026-11-23.
 *
 * | App | Flyer | Sources |
 * |---|---|---|
 * | 18 | 19 | Shankaramurthy, *Karnataka Sangeetha Tarangini-1*, sarali 9; Anjali Sudheer 3 |
 * | 19 | 20 | Shankaramurthy sarali 10; Anjali Sudheer 4; VijayaDhwani 5 |
 * | 20 | 21 | sriku.org varisai 6 (single source) |
 * | 21 | 22 | eViolinGuru 13 (single source) |
 * | 22–25 | 23–26 | Shankaramurthy dhatu sarali 1–4 (single source; 22 is a symmetric relative of 15) |
 * | 26–30 | 27–31 | eViolinGuru 15–19 (single source) |
 *
 * The single-source ones are in by the owner's decision, as on the flyer. On
 * 2026-11-23 the online single sources were re-read directly and agree cell
 * for cell, octaves included: eViolinGuru 13 and 15–19 (case marks octave;
 * it has the middle G in 29's `S′ G M G` and the leaps in 30's
 * `S S′ N D` / `S′ S R G`) and sriku.org varisai 6. Shankaramurthy is
 * a scan read by eye for the flyer, not re-read here. The flyer asks for a
 * teacher's check of the octaves in 29 and 30 (flyer nos. 29 and 30).
 *
 * 31–32 are from the flyer's later positions (nos. 37–38), from a book by
 * Suresh Narayanan (title not recorded; a photograph of one page was supplied
 * on 2026-11-22).
 *
 * | App | Flyer | Sources |
 * |---|---|---|
 * | 31 | 37 | Suresh Narayanan no. 12 |
 * | 32 | 38 | Suresh Narayanan no. 16 (lines 1, 2 and 4 match no. 16; line 3 differs) |
 *
 * The flyer's nos. 18 and 32–36 are the study book's §7.4 nos. 10–14 and
 * sriku.org varisai 10 final part, already in the app as Madhya Sthayi 1–6.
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
S R G M | P D | N S′ || S R G M | P D | N S′
S′ N D P | M G | R S || S′ N D P | M G | R S

8
S R G M | P M | G R || S R G M | P D | N S′
S′ N D P | M P | D N || S′ N D P | M G | R S

9
S R G M | R G | M P || S R G M | P D | N S′
S′ N D P | N D | P M || S′ N D P | M G | R S

10
S R G M | P M | D P || S R G M | P D | N S′
S′ N D P | M P | G M || S′ N D P | M G | R S

11
R S G R | M G | P M || S R G M | P D | N S′
N S′ D N | P D | M P || S′ N D P | M G | R S

12
G R S M | G R | P M || S R G M | P D | N S′
D N S′ P | D N | M P || S′ N D P | M G | R S

13
M G R S | P M | G R || S R G M | P D | N S′
P D N S′ | M P | D N || S′ N D P | M G | R S

14
S R S G | R M | G R || S R G M | P D | N S′
S′ N S′ D | N P | D N || S′ N D P | M G | R S

15
S G R M | G P | M G || S R G M | P D | N S′
S′ D N P | D M | P D || S′ N D P | M G | R S

16
S R G M | S′ N | D P || S R G M | P D | N S′
S′ N D P | S R | G M || S′ N D P | M G | R S

17
S R G M | S M | G R || S R G M | P D | N S′
S′ N D P | S′ P | D N || S′ N D P | M G | R S

18
S R G M | S R | S R || S R G M | P D | N S′
S′ N D P | S′ N | S′ N || S′ N D P | M G | R S

19
S R G M | P , | P , || S R G M | P D | N S′
S′ N D P | M , | M , || S′ N D P | M G | R S

20
S R G M | P P | S R || S R G M | P D | N S′
S′ N D P | M M | S′ N || S′ N D P | M G | R S

21
S R S G | S M | S P || S R G M | P D | N S′
S′ N S′ D | S′ P | S′ M || S′ N D P | M G | R S

22
S R S G | S M | G R || S R G M | P D | N S′
S′ N S′ D | S′ P | D N || S′ N D P | M G | R S

23
S G R M | G P | M D || S R G M | P D | N S′
S′ D N P | D M | P G || S′ N D P | M G | R S

24
S M R P | G D | M N || S R G M | P D | N S′
S′ P N M | D G | P R || S′ N D P | M G | R S

25
S M R G | S R | G M || S R G M | P D | N S′
S′ P N D | S′ N | D P || S′ N D P | M G | R S

26
S M G R | S P | M G || S R G M | P D | N S′
S′ P D N | S′ M | P D || S′ N D P | M G | R S

27
S M G M | R G | S R || S R G M | P D | N S′
S′ P D P | N D | S′ N || S′ N D P | M G | R S

28
S P M P | G M | R G || S R G M | P D | N S′
S′ M P M | D P | N D || S′ N D P | M G | R S

29
S D P D | M P | G M || S R G M | P D | N S′
S′ G M G | P M | D P || S′ N D P | M G | R S

30
S S′ N D | P M | G R || S R G M | P D | N S′
S′ S R G | M P | D N || S′ N D P | M G | R S

31
S R S G | R G | M G || S R G M | P D | N S′
S′ N S′ D | N D | P D || S′ N D P | M G | R S

32
S R G M | S′ N | D P || S R G M | P D | N S′
P D N S′ | M G | R S || S′ N D P | M G | R S
""".trimIndent()
