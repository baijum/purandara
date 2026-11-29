package com.baijum.purandara.domain.varisai.catalog

/**
 * Janta Varisai 1–12, in Mayamalavagowla. Traditional exercises.
 *
 * 1–7 are copied verbatim from the `varisai` blocks of the author's
 * Mayamalavagowla practice workbook so they can be compared line by line.
 *
 * 8–12 are from published web sources, added at the owner's request on
 * 2026-11-30. Sources (all agree cell for cell where they overlap):
 *
 * | No. | Sources |
 * |---|---|
 * | 8 | karnatik.com lesson 2 no. 6; carnatic-circle.com no. 5; madhuraswarangal.com no. 6; VijayaDhwani no. 6 |
 * | 9 | karnatik.com lesson 2 no. 9; madhuraswarangal.com no. 9A |
 * | 10 | karnatik.com lesson 2 no. 10; madhuraswarangal.com no. 10 |
 * | 11 | karnatik.com lesson 2 no. 11; madhuraswarangal.com no. 11 |
 * | 12 | karnatik.com lesson 2 no. 12; carnatic-circle.com no. 8; madhuraswarangal.com no. 9; VijayaDhwani no. 9 |
 *
 * Notation grammar: docs/plan.md, section 3.2.
 */
internal val JANTA_VARISAI_NOTATION: String = """
1
SS RR GG MM | PP DD | NN S′S′
S′S′ NN DD PP | MM GG | RR SS

2
SS RR GG MM | RR GG | MM PP
GG MM PP DD | MM PP | DD NN
PP DD NN S′S′ | S′S′ NN | DD PP
NN DD PP MM | DD PP | MM GG
PP MM GG RR | MM GG | RR SS

3
SS RR GG RR | SS RR | GG MM
RR GG MM GG | RR GG | MM PP
GG MM PP MM | GG MM | PP DD
MM PP DD PP | MM PP | DD NN
PP DD NN DD | PP DD | NN S′S′
S′S′ NN DD NN | S′S′ NN | DD PP
NN DD PP DD | NN DD | PP MM
DD PP MM PP | DD PP | MM GG
PP MM GG MM | PP MM | GG RR
MM GG RR GG | MM GG | RR SS

4
SS RR GS RG | SS RR | GG MM
RR GG MR GM | RR GG | MM PP
GG MM PG MP | GG MM | PP DD
MM PP DM PD | MM PP | DD NN
PP DD NP DN | PP DD | NN S′S′
S′S′ NN DS ND | S′S′ NN | DD PP
NN DD PN DP | NN DD | PP MM
DD PP MD PM | DD PP | MM GG
PP MM GP MG | PP MM | GG RR
MM GG RM GR | MM GG | RR SS

5
SS RS SR SR | SS RR | GG MM
RR GR RG GM | GG MM | PP DD
GG MG GM MP | MM PP | DD NN
MM PM MP PD | PP DD | NN S′S′
PP DP PD S′N | S′S′ NN | DD PP
S′S′ NS′ S′N ND | NN DD | PP MM
NN DN ND DP | DD PP | MM GG
DD PD DP PM | PP MM | GG RR
PP MP PM MG | MM GG | RR SS
MM GM MG GR | MM GG | RR SS

6
SS SR RR GG | SS RR | GG MM
RR RG GG MM | RR GG | MM PP
GG GM MM PP | GG MM | PP DD
MM MP PP DD | MM PP | DD NN
PP PD DD NN | PP DD | NN S′S′
S′S′ S′N NN DD | S′S′ NN | DD PP
NN ND DD PP | NN DD | PP MM
DD DP PP MM | DD PP | MM GG
PP PM MM GG | PP MM | GG RR
MM MG GG RR | MM GG | RR SS

7
S , S R | , R | G G || S S R R | G G M M
R , R G | , G | M M || R R G G | M M P P
G , G M | , M | P P || G G M M | P P D D
M , M P | , P | D D || M M P P | D D N N
P , P D | , D | N N || P P D D | N N S′ S′
S′ , S′ N | , N | D D || S′ S′ N N | D D P P
N , N D | , D | P P || N N D D | P P M M
D , D P | , P | M M || D D P P | M M G G
P , P M | , M | G G || P P M M | G G R R
M , M G | , G | R R || M M G G | R R S S

8
S S , R | R , | G G || S S R R | G G M M
R R , G | G , | M M || R R G G | M M P P
G G , M | M , | P P || G G M M | P P D D
M M , P | P , | D D || M M P P | D D N N
P P , D | D , | N N || P P D D | N N S′ S′
S′ S′ , N | N , | D D || S′ S′ N N | D D P P
N N , D | D , | P P || N N D D | P P M M
D D , P | P , | M M || D D P P | M M G G
P P , M | M , | G G || P P M M | G G R R
M M , G | G , | R R || M M G G | R R S S

9
S , R G | , S | R G || S S R R | G G M M
R , G M | , R | G M || R R G G | M M P P
G , M P | , G | M P || G G M M | P P D D
M , P D | , M | P D || M M P P | D D N N
P , D N | , P | D N || P P D D | N N S′ S′
S′ , N D | , S′ | N D || S′ S′ N N | D D P P
N , D P | , N | D P || N N D D | P P M M
D , P M | , D | P M || D D P P | M M G G
P , M G | , P | M G || P P M M | G G R R
M , G R | , M | G R || M M G G | R R S S

10
S R , G | , S | R G || S S R R | G G M M
R G , M | , R | G M || R R G G | M M P P
G M , P | , G | M P || G G M M | P P D D
M P , D | , M | P D || M M P P | D D N N
P D , N | , P | D N || P P D D | N N S′ S′
S′ N , D | , S′ | N D || S′ S′ N N | D D P P
N D , P | , N | D P || N N D D | P P M M
D P , M | , D | P M || D D P P | M M G G
P M , G | , P | M G || P P M M | G G R R
M G , R | , M | G R || M M G G | R R S S

11
S , R , | G S | R G || S S R R | G G M M
R , G , | M R | G M || R R G G | M M P P
G , M , | P G | M P || G G M M | P P D D
M , P , | D M | P D || M M P P | D D N N
P , D , | N P | D N || P P D D | N N S′ S′
S′ , N , | D S′ | N D || S′ S′ N N | D D P P
N , D , | P N | D P || N N D D | P P M M
D , P , | M D | P M || D D P P | M M G G
P , M , | G P | M G || P P M M | G G R R
M , G , | R M | G R || M M G G | R R S S

12
SS MM GG RR | SS RR | GG MM
RR PP MM GG | RR GG | MM PP
GG DD PP MM | GG MM | PP DD
MM NN DD PP | MM PP | DD NN
PP S′S′ NN DD | PP DD | NN S′S′
S′S′ PP DD NN | S′S′ NN | DD PP
NN MM PP DD | NN DD | PP MM
DD GG MM PP | DD PP | MM GG
PP RR GG MM | PP MM | GG RR
MM SS RR GG | MM GG | RR SS
""".trimIndent()
