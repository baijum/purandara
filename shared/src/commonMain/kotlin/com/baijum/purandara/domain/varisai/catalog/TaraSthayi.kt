package com.baijum.purandara.domain.varisai.catalog

/**
 * Tara Sthayi (Melsthayi) Varisai 1–5, in Mayamalavagowla.
 *
 * Upper-octave exercises that reach one note further into the tara sthayi
 * with each varisai: 1 touches S′ (already the top of madhya sthayi),
 * 2 reaches R′, 3 G′, 4 M′, 5 P′. Each varisai stacks a new phrase on
 * the previous ones, so varisai 1 has 4 avartas and varisai 5 has 12.
 *
 * Sources (all three agree cell for cell):
 * - karnatik.com, Beginners' Lesson 4 (Melsthayi varisai)
 * - carnatic-circle.com, Melsthayi varisai
 * - madhuraswarangal.com, Melsthayi varisai
 *
 * Notation grammar: docs/plan.md, section 3.2.
 */
internal val TARA_STHAYI_NOTATION: String = """
1
S R G M | P D | N S′ || S′ , , , | S′ , | , ,
D N S′ R′ | S′ N | D P || S′ N D P | M G | R S

2
S R G M | P D | N S′ || S′ , , , | S′ , | , ,
D N S′ R′ | S′ S′ | R′ S′ || S′ R′ S′ N | D P | M P
D N S′ R′ | S′ N | D P || S′ N D P | M G | R S

3
S R G M | P D | N S′ || S′ , , , | S′ , | , ,
D N S′ R′ | G′ R′ | S′ R′ || S′ R′ S′ N | D P | M P
D N S′ R′ | S′ S′ | R′ S′ || S′ R′ S′ N | D P | M P
D N S′ R′ | S′ N | D P || S′ N D P | M G | R S

4
S R G M | P D | N S′ || S′ , , , | S′ , | , ,
D N S′ R′ | G′ M′ | G′ R′ || S′ R′ S′ N | D P | M P
D N S′ R′ | G′ R′ | S′ R′ || S′ R′ S′ N | D P | M P
D N S′ R′ | S′ S′ | R′ S′ || S′ R′ S′ N | D P | M P
D N S′ R′ | S′ N | D P || S′ N D P | M G | R S

5
S R G M | P D | N S′ || S′ , , , | S′ , | , ,
D N S′ R′ | G′ M′ | P′ M′ || G′ R′ S′ N | D P | M P
D N S′ R′ | G′ M′ | G′ R′ || S′ R′ S′ N | D P | M P
D N S′ R′ | G′ R′ | S′ R′ || S′ R′ S′ N | D P | M P
D N S′ R′ | S′ S′ | R′ S′ || S′ R′ S′ N | D P | M P
D N S′ R′ | S′ N | D P || S′ N D P | M G | R S
""".trimIndent()
