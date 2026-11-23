package com.baijum.purandara.domain.varisai.catalog

/**
 * Madhya Sthayi Varisai 1–6, in Mayamalavagowla. Traditional exercises.
 *
 * 1–5 are copied verbatim from the `varisai` blocks of the author's
 * Mayamalavagowla practice workbook so they can be compared line by line.
 *
 * 6 is from the owner's Sarali varisai flyer (`carnatic-music/flyers/sarali-varisai`,
 * no. 36), added at the owner's request on 2026-11-23. Its one source is
 * sriku.org's sarali varisai page, varisai 10, which runs 1–5 as one varisai
 * and ends with this part; re-read there on 2026-11-23 and it agrees cell for
 * cell (`Sr Gr Gm Gm Gm Pm Pd Pd` / `S+N dN dP dP mP mG mG rS`). Single
 * source by the owner's decision.
 *
 * Notation grammar: docs/plan.md, section 3.2.
 */
internal val MADHYA_STHAYI_NOTATION: String = """
1
S R G M | P , | G M || P , , , | P , | , ,
G M P D | N D | P M || G M P G | M G | R S

2
S′ , N D | N , | D P || D , P M | P , | P ,
G M P D | N D | P M || G M P G | M G | R S

3
S′ S′ N D | N N | D P || D D P M | P , | P ,
G M P D | N D | P M || G M P G | M G | R S

4
S R G R | G , | G M || P M P , | D P | D ,
M P D P | D N | D P || M P D P | M G | R S

5
S R G M | P , | P , || D D P , | M M | P ,
D N S′ , | S′ N | D P || S′ N D P | M G | R S

6
S R G R | G M | G M || G M P M | P D | P D
S′ N D N | D P | D P || M P M G | M G | R S
""".trimIndent()
