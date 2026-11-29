package com.baijum.purandara.domain.varisai.catalog

/**
 * Mandra Sthayi Varisai 1–5, in Mayamalavagowla.
 *
 * Lower-octave exercises that reach one note further into the mandra sthayi
 * with each varisai: 1 touches Nˌ, 2 reaches Nˌ again (with a different
 * figure), 3 Dˌ, 4 Pˌ, 5 Mˌ. Each varisai stacks a new phrase on
 * the previous ones, so varisai 1 has 4 avartas and varisai 5 has 12.
 *
 * Sources (all three agree cell for cell):
 * - karnatik.com, Beginners' Lesson 5 (Mandra sthayi varisai)
 * - carnatic-circle.com, Mandra sthayi varisai
 * - madhuraswarangal.com, Mandra sthayi varisai
 *
 * Notation grammar: docs/plan.md, section 3.2.
 */
internal val MANDRA_STHAYI_NOTATION: String = """
1
S′ N D P | M G | R S || S , , , | S , | , ,
G R S Nˌ | S R | G M || S R G M | P D | N S′

2
S′ N D P | M G | R S || S , , , | S , | , ,
G R S Nˌ | S S | Nˌ S || S Nˌ S R | G M | P M
G R S Nˌ | S R | G M || S R G M | P D | N S′

3
S′ N D P | M G | R S || S , , , | S , | , ,
G R S Nˌ | Dˌ Nˌ | S Nˌ || S Nˌ S R | G M | P M
G R S Nˌ | S S | Nˌ S || S Nˌ S R | G M | P M
G R S Nˌ | S R | G M || S R G M | P D | N S′

4
S′ N D P | M G | R S || S , , , | S , | , ,
G R S Nˌ | Dˌ Pˌ | Dˌ Nˌ || S Nˌ S R | G M | P M
G R S Nˌ | Dˌ Nˌ | S Nˌ || S Nˌ S R | G M | P M
G R S Nˌ | S S | Nˌ S || S Nˌ S R | G M | P M
G R S Nˌ | S R | G M || S R G M | P D | N S′

5
S′ N D P | M G | R S || S , , , | S , | , ,
G R S Nˌ | Dˌ Pˌ | Mˌ Pˌ || Dˌ Nˌ S R | G M | P M
G R S Nˌ | Dˌ Pˌ | Dˌ Nˌ || S Nˌ S R | G M | P M
G R S Nˌ | Dˌ Nˌ | S Nˌ || S Nˌ S R | G M | P M
G R S Nˌ | S S | Nˌ S || S Nˌ S R | G M | P M
G R S Nˌ | S R | G M || S R G M | P D | N S′
""".trimIndent()
