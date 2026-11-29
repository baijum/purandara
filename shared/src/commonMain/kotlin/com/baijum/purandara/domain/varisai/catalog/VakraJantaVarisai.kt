package com.baijum.purandara.domain.varisai.catalog

/**
 * Vakra Janta Varisai 1–4, in Mayamalavagowla. Traditional exercises.
 *
 * 1–2 are copied verbatim from the `varisai` blocks of the author's
 * Mayamalavagowla practice workbook so they can be compared line by line.
 *
 * Vakra Janta 3 (from the workbook) is omitted: its lines have 10
 * aksharas and its comma timing is unconfirmed (see docs/plan.md, section 3.4).
 *
 * 3–4 are from published web sources, added at the owner's request on
 * 2026-11-30.
 *
 * | No. | Sources |
 * |---|---|
 * | 3 | karnatik.com lesson 2 no. 8; carnatic-circle.com no. 7; madhuraswarangal.com no. 8; VijayaDhwani no. 8 |
 * | 4 | sriku.org varisai 9 (single source) |
 *
 * Notation grammar: docs/plan.md, section 3.2.
 */
internal val VAKRA_JANTA_VARISAI_NOTATION: String = """
1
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

2
SM GM RG SR | SS RR | GG MM
RP MP GM RG | RR GG | MM PP
GD PD MG GM | GG MM | PP DD
MN DN PD MP | MM PP | DD NN
PS′ NS′ DN PD | PP DD | NN S′S′
S′P DP ND S′N | S′S′ NN | DD PP
NM PM DP ND | NN DD | PP MM
DG MG PM DP | DD PP | MM GG
PR GR MG PM | PP MM | GG RR
MS RS GR MG | MM GG | RR SS

3
S S S R | R R | G G || S S R R | G G M M
R R R G | G G | M M || R R G G | M M P P
G G G M | M M | P P || G G M M | P P D D
M M M P | P P | D D || M M P P | D D N N
P P P D | D D | N N || P P D D | N N S′ S′
S′ S′ S′ N | N N | D D || S′ S′ N N | D D P P
N N N D | D D | P P || N N D D | P P M M
D D D P | P P | M M || D D P P | M M G G
P P P M | M M | G G || P P M M | G G R R
M M M G | G G | R R || M M G G | R R S S

4
SR RG RG GM | SS RR | GG MM
RG GM GM MP | RR GG | MM PP
GM MP MP PD | GG MM | PP DD
MP PD PD DN | MM PP | DD NN
PD DN DN NS′ | PP DD | NN S′S′
S′N ND ND DP | S′S′ NN | DD PP
ND DP DP PM | NN DD | PP MM
DP PM PM MG | DD PP | MM GG
PM MG MG GR | PP MM | GG RR
MG GR GR RS | MM GG | RR SS
""".trimIndent()
