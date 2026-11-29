package com.baijum.purandara.domain.varisai.catalog

/**
 * Jatiswaram 1 (Mohanam, Adi), from the eViolinGuru ebook
 * (eviolinguru.com/jathiswaram--swarajathi.html, Jathiswaram 2). The
 * composer is not attributed. No sahitya — swaras only.
 *
 * Mohanam is pentatonic (S R₂ G₃ P D₂, ascending and descending); the
 * only tara sthayi note is S′. Each avarta has 16 cells (Adi, beat: 2).
 * After each charanam the pallavi returns.
 *
 * Sources:
 * - eViolinGuru ebook PDF (single-page image, case marks octave:
 *   lowercase = madhya, uppercase = tara; `;` = 2-cell hold)
 *
 * Notation grammar: docs/plan.md, section 3.2.
 */
internal val JATISWARAM_NOTATION: String = """
1
title: Jatiswaram
raga: mohanam
tala: adi
beat: 2
[pallavi]
G , , , P , , , | G , R , | S , , ,
R , G , S , , , | R , D , | S , R ,
G , P , D , P , | D , D , | S′ , , ,
S′ , D , P , D , | P , G , | R , S R
[charanam 1]
D , P , G , R , | G , P , | D , S′ ,
P , D , G , P , | P , G , | R , S R
(pallavi)
[charanam 2]
D , P D P , G , | P , , , | P , G P
G , R , G , , , | R , S D | S , R ,
G , R , P , G , | D , P , | S′ , D ,
P , , , D P G R | G R S D | P D S R
(pallavi)
[charanam 3]
D , , D P , G P | G , R G | R , R ,
, G R , S R S , | D S D , | P , , P
D , , D S , , S | R , , R | G , , ,
, , P D S′ , , , | D P G R | G R S R
(pallavi)
""".trimIndent()
