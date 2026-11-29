package com.baijum.purandara.domain.varisai

import com.baijum.purandara.domain.HarmoniumBank
import com.baijum.purandara.domain.Note
import com.baijum.purandara.domain.Octave
import com.baijum.purandara.domain.Raga
import com.baijum.purandara.domain.Shruti
import com.baijum.purandara.domain.Swara
import com.baijum.purandara.domain.SwaraLetter
import com.baijum.purandara.domain.Tala
import com.baijum.purandara.domain.Tuning

/**
 * A swara as written: a letter, its octave, and optionally the [variant]
 * the raga's default for the letter is overridden with (a digit after the
 * letter, e.g. `D1` in a Bhairavi gitam). `S′` is S in the tara octave;
 * `Ḍ` (a dot below) is D in the mandra octave.
 */
data class WrittenSwara(
    val letter: SwaraLetter,
    val octave: Octave = Octave.MADHYA,
    val variant: Swara? = null,
) {
    /** The letter with its octave mark, without the variant digit. */
    val baseText: String get() = letter.symbol + when (octave) {
        Octave.TARA -> "′"
        Octave.MANDRA -> "\u0323"
        Octave.MADHYA -> ""
    }

    /** The variant digit as written ("1" of `D1`), or null without a variant. */
    val variantDigit: String? get() = variant?.name?.removePrefix(letter.name)

    override fun toString(): String = letter.symbol + (variantDigit ?: "") + when (octave) {
        Octave.TARA -> "′"
        Octave.MANDRA -> "\u0323"
        Octave.MADHYA -> ""
    }

    /** For screen readers: a dot below is not read aloud, so mandra is "low D". */
    fun spoken(): String = if (octave == Octave.MANDRA) "low ${letter.symbol}" else toString()

    /**
     * The digit shown after the letter: the written [variantDigit], or, with
     * [numbersIn] a raga (swara numbers on, docs/plan-raga-followups.md F2),
     * the number of the swara the raga gives the letter ("2" of G2). Null for
     * S and P, which have none.
     */
    fun digitIn(numbersIn: Raga?): String? =
        variantDigit ?: numbersIn?.let { swaraIn(it).name.removePrefix(letter.name).ifEmpty { null } }

    /** [spoken] with [digitIn]'s digit: "G2", "low N2". */
    fun spoken(numbersIn: Raga?): String {
        val digit = digitIn(numbersIn).orEmpty()
        return when (octave) {
            Octave.MANDRA -> "low ${letter.symbol}$digit"
            Octave.TARA -> "${letter.symbol}$digit′"
            Octave.MADHYA -> "${letter.symbol}$digit"
        }
    }

    /** The pitch class this written swara sounds: its [variant], or the raga's default for the letter. */
    fun swaraIn(raga: Raga): Swara = variant ?: raga.swara(letter)
}

/** One akshara of written notation. */
sealed interface Akshara {
    /** One or more swaras sharing the akshara evenly (`S`, `SR`, `SRGM`). */
    data class Swaras(val swaras: List<WrittenSwara>) : Akshara {
        init {
            require(swaras.isNotEmpty()) { "an akshara needs at least one swara" }
        }

        override fun toString(): String = swaras.joinToString("")

        /** For screen readers; spaced out when a mandra swara is spoken as "low D". */
        fun spoken(): String =
            swaras.joinToString(if (swaras.any { it.octave == Octave.MANDRA }) " " else "") { it.spoken() }

        /** [spoken] with swara numbers from [numbersIn] (null: as written). */
        fun spoken(numbersIn: Raga?): String = if (numbersIn == null) {
            spoken()
        } else {
            // With numbers every swara reads apart ("G2 M1"), not run together.
            swaras.joinToString(" ") { it.spoken(numbersIn) }
        }
    }

    /** Karvai (`,`): the previous swara continues through this akshara. */
    data object Karvai : Akshara {
        override fun toString(): String = ","
    }

    /** A rest (`_`): silence — nothing sounds, and nothing is held through this akshara. */
    data object Rest : Akshara {
        override fun toString(): String = "_"
    }
}

/**
 * One avarta (tala cycle) of notation. In a gitam, [section] names the part
 * this avarta starts ("Pallavi", "Charanam 1"; null when it continues one),
 * and [words] holds the sahityam: one syllable per akshara, `-` where the
 * previous syllable is held, two joined by `·` when an akshara has two swaras.
 * [speed] is the playback speed of this sung avarta (a `(pallavi @2)` repeat
 * copies carry 2): the cells play twice as fast while the tala keeps its beat.
 */
data class Avarta(
    val aksharas: List<Akshara>,
    val section: String? = null,
    val words: List<String>? = null,
    val speed: Int = 1,
) {
    init {
        require(words == null || words.size == aksharas.size) { "words must match the aksharas" }
    }

    override fun toString(): String = aksharas.joinToString(" ")

    /** The words to read aloud ("sri ga na na tha"), skipping held syllables; null without words. */
    fun spokenWords(): String? =
        words?.filter { it != HELD }?.joinToString(" ") { it.replace("·", " ") }

    /**
     * Text for screen readers: angas separated by commas, a karvai spoken as
     * [karvaiWord] (localised by the caller), e.g. "S R G M, P hold, S R".
     */
    fun spoken(tala: Tala, karvaiWord: String): String {
        // Written several to a beat (a swarajati), holds inside a beat aren't read out.
        val perBeat = maxOf(1, aksharas.size / tala.aksharas)
        return aksharas.mapIndexedNotNull { i, a ->
            val word = when (a) {
                Akshara.Karvai -> if (perBeat > 1) null else karvaiWord
                Akshara.Rest -> null
                is Akshara.Swaras -> a.spoken()
            }
            word?.let { i to it }
        }.mapIndexed { n, (i, word) ->
            when {
                n == 0 -> word
                tala.startsAngaAt(i, perBeat) -> ", $word"
                else -> " $word"
            }
        }.joinToString("")
    }
}

/** What the notation of a piece with words (a gitam) shows: a practice setting. */
enum class WordsDisplay {
    SWARAS,
    WORDS,
    BOTH,
    ;

    val showsSwaras: Boolean get() = this != WORDS
    val showsWords: Boolean get() = this != SWARAS
}

/**
 * Whether the notation shows each swara's number (`R₂ G₂`) as well as the
 * letter (docs/plan-raga-followups.md F2). A number written in the notation
 * (`D1` in a gitam) always shows.
 */
enum class SwaraNumbers {
    OFF,

    /** For the varisais and alankarams when they are sung in a raga other than Mayamalavagowla. */
    OTHER_RAGAS,
    ALWAYS,
    ;

    /** The raga whose numbers [varisai]'s notation shows, or null for letters as written. */
    fun ragaFor(varisai: Varisai): Raga? = when (this) {
        OFF -> null
        ALWAYS -> varisai.raga
        OTHER_RAGAS -> varisai.raga.takeIf { varisai.set.followsChosenRaga && it != Raga.MAYAMALAVAGOWLA }
    }
}

/** One section of a piece: its heading and its first and last avarta (inclusive). */
data class SectionSpan(val label: String, val firstAvarta: Int, val lastAvarta: Int)

/** In [Avarta.words]: the previous syllable is held through this akshara. */
const val HELD: String = "-"

/** The graded exercise sets, in teaching order, with what each trains (varisais: from the workbook). */
enum class VarisaiSet(val title: String, val description: String, val shortTitle: String = title) {
    PLAIN_SCALE("Plain scale", "The seven swaras up and down: settle each one against the tanpura."),
    SARALI("Sarali Varisai", "A short figure set against the plain ascent and descent: steady pitch, even timing."),
    MADHYA_STHAYI("Madhya Sthayi Varisai", "Longer figures across the octave: later, teacher-guided studies.", "Madhya Sthayi"),
    TARA_STHAYI("Tara Sthayi Varisai", "Phrases reaching into the upper octave, one note further each time.", "Tara Sthayi"),
    MANDRA_STHAYI("Mandra Sthayi Varisai", "Phrases reaching into the lower octave, one note further each time.", "Mandra Sthayi"),
    JANTA("Janta Varisai", "Each swara sung as a pair: clean, even repeated notes."),
    VAKRA_JANTA("Vakra Janta Varisai", "Paired notes in zigzags: find the next note without sliding.", "Vakra Janta"),
    DHATTU("Dhattu Varisai", "Leaps over a note and back: reach a distant pitch without sliding."),
    ALANKARAM("Alankaram", "One climbing figure in each of the seven suladi talas: keep the tala as you sing."),
    GITAM("Gitam", "First songs, with words: Purandara Dasa's gitams in raga Malahari, then others."),
    SWARAJATI("Swarajati", "Longer songs with several swaras to a beat: each charanam sung as swaras, then with words."),
    JATISWARAM("Jatiswaram", "Like a swarajati but swaras only, no words: the pallavi returns after each charanam."),
    VARNAM("Varnam", "The first tana varnams, in two kalai: the purvanga sung in two speeds, the uttaranga in the second."),
    ;

    /**
     * Whether the set is sung in the raga the student chooses for the varisais
     * (docs/plan-other-ragas.md): the varisais and alankarams, written in
     * Mayamalavagowla. Gitams, swarajatis and varnams keep their own ragas.
     */
    val followsChosenRaga: Boolean
        get() = when (this) {
            PLAIN_SCALE, SARALI, MADHYA_STHAYI, TARA_STHAYI, MANDRA_STHAYI, JANTA, VAKRA_JANTA, DHATTU, ALANKARAM -> true
            GITAM, SWARAJATI, JATISWARAM, VARNAM -> false
        }

    /**
     * Whether a set can be practised as one run, varisai after varisai
     * (`docs/plan-practice-run.md`). The numbered varisai sets can; the plain
     * scale (one exercise) and the pieces with sections and written speeds
     * cannot yet.
     */
    val practisesAsRun: Boolean
        get() = when (this) {
            SARALI, MADHYA_STHAYI, TARA_STHAYI, MANDRA_STHAYI, JANTA, VAKRA_JANTA, DHATTU -> true
            PLAIN_SCALE, ALANKARAM, GITAM, SWARAJATI, JATISWARAM, VARNAM -> false
        }
}

/**
 * One numbered exercise, in its [tala] and [raga]. [name] is the title of a
 * named piece (a gitam); exercises without one are titled by set and number.
 */
data class Varisai(
    val set: VarisaiSet,
    val number: Int,
    val avartas: List<Avarta>,
    val tala: Tala = Tala.ADI,
    val raga: Raga = Raga.MAYAMALAVAGOWLA,
    val name: String? = null,
    /**
     * Written aksharas (notation cells) per tala beat: 1, 2 or 4, or 5 for a
     * khanda-gati section (`beat:`). A `beat:` line inside a piece overrides
     * a section's gati, so [beat] is the piece's default — [cellsPerBeatIn]
     * gives each avarta's own.
     */
    val beat: Int = 1,
    /** A shorter [name] for the top bar (`short:`), e.g. "Rara Venu". */
    val shortName: String? = null,
    /**
     * Counts per tala beat (`kalai: 2`): a varnam's Adi tala is counted in
     * two kalai, 16 counts to the cycle. The tala strip and the click follow
     * these counts ([Tala.countsAt]); the notation itself stays written
     * [beat] cells to a beat.
     */
    val kalai: Int = 1,
) {
    /** Written aksharas per tala beat in [avarta]: the piece's [beat], or a section's override. */
    fun cellsPerBeatIn(avarta: Int): Int = avartas[avarta].aksharas.size / tala.aksharas

    /** Where avarta [avarta]'s notation starts a new row (cells), and the cells in its longest row. */
    fun rowStartsIn(avarta: Int): List<Int> = tala.rowStartsFor(cellsPerBeatIn(avarta))
    fun rowCellsIn(avarta: Int): Int = tala.rowCellsFor(cellsPerBeatIn(avarta))

    /** Whether notation cell [cell] of avarta [avarta] starts an anga (an anga bar goes before it). */
    fun startsAnga(avarta: Int, cell: Int): Boolean = tala.startsAngaAt(cell, cellsPerBeatIn(avarta))

    /**
     * Title short enough for a phone's top bar, e.g. "Alankaram 1" or
     * "Vakra Janta 2" (the screen shows the tala and raga separately).
     */
    val shortTitle: String
        get() = shortName ?: name ?: when (set) {
            VarisaiSet.PLAIN_SCALE -> set.title
            else -> "${set.shortTitle} $number"
        }

    /**
     * Stable identifier, e.g. `sarali-4`. A varisai or alankaram sung in
     * another raga than Mayamalavagowla ([inRaga]) adds the raga's key,
     * `sarali-4@kalyani`, so its practice history is kept apart.
     */
    val id: String
        get() {
            val base = "${set.name.lowercase().replace('_', '-')}-$number"
            return if (set.followsChosenRaga && raga != Raga.MAYAMALAVAGOWLA) "$base$RAGA_SEPARATOR${raga.key}" else base
        }

    /**
     * This exercise sung in [raga] (docs/plan-other-ragas.md). Only the sets
     * that [VarisaiSet.followsChosenRaga] change; gitams, swarajatis and
     * varnams keep their own raga.
     */
    fun inRaga(raga: Raga): Varisai = if (set.followsChosenRaga && raga != this.raga) copy(raga = raga) else this

    companion object {
        /** Between an exercise's id and the raga it is sung in: `sarali-4@kalyani`. */
        const val RAGA_SEPARATOR: Char = '@'
    }

    /** Display title, e.g. "Sarali Varisai 4". */
    val title: String
        get() = name ?: when (set) {
            VarisaiSet.PLAIN_SCALE -> set.title
            VarisaiSet.ALANKARAM -> "${set.title} $number · ${tala.name} tala"
            else -> "${set.title} $number"
        }

    /**
     * The Sa choices (MIDI, within [Shruti.SA_RANGE]) at which every note of
     * this piece is inside the harmonium samples, for any fine-tune and
     * either tuning. Every varisai and alankaram allows the whole range; a
     * gitam that climbs to upper Ma does not allow the highest Sa.
     */
    val playableSaMidis: IntRange by lazy {
        val notes = avartas.flatMap { it.aksharas }.filterIsInstance<Akshara.Swaras>().flatMap { it.swaras }
            .map { Note(it.swaraIn(raga), it.octave) }.distinct()
        val ok = Shruti.SA_RANGE.filter { midi ->
            Shruti.FINE_TUNE_RANGE.let { listOf(it.first, it.last) }.all { cents ->
                val sa = Shruti.saHz(midi, cents)
                Tuning.entries.all { tuning -> notes.all { HarmoniumBank.playbackFor(tuning.frequency(it, sa)) != null } }
            }
        }
        if (ok.isEmpty()) IntRange.EMPTY else ok.first()..ok.last()
    }

    /**
     * The piece's sections in sung order, each by its first appearance (a
     * returning pallavi is listed once): what "practise one section" offers.
     * Empty for exercises without sections.
     */
    val sections: List<SectionSpan>
        get() {
            val starts = avartas.indices.filter { avartas[it].section != null }
            val seen = mutableSetOf<String>()
            return starts.mapIndexedNotNull { k, start ->
                val label = avartas[start].section!!
                val end = (starts.getOrNull(k + 1) ?: avartas.size) - 1
                if (seen.add(label)) SectionSpan(label, start, end) else null
            }
        }

    /** The playable Sa nearest to [saMidi] (itself when it is playable). */
    fun nearestPlayableSa(saMidi: Int): Int = saMidi.coerceIn(playableSaMidis)

    /** Written aksharas across all avartas. */
    val aksharaCount: Int get() = avartas.sumOf { it.aksharas.size }
}
