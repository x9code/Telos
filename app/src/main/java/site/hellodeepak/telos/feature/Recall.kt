package site.hellodeepak.telos

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import kotlin.random.Random
import kotlinx.coroutines.*

@Composable fun ConceptRow(c: Concept, go: (String) -> Unit) {
    Gap()
    Title(c.name, 22)
    Prose(c.definition, 17)
    Link("Read · " + c.unit.title) {
        val at = c.unit.blocks.indexOfFirst { c.name.normal() in it.body.normal() }
        go(c.unit.key + ":" + (at + 1))
    }
    HorizontalDivider()
}

@Composable fun Recall(index: StudyIndex, go: (String) -> Unit) {
    var seed by rememberSaveable { mutableIntStateOf(Random.nextInt()) }
    var position by rememberSaveable { mutableIntStateOf(0) }
    var revealed by rememberSaveable { mutableStateOf(false) }
    var missed by rememberSaveable { mutableStateOf("") }
    val deck = remember(seed) { index.cards(seed) }
    val card = deck.getOrNull(position)
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    fun advance() {
        position++
        revealed = false
        scope.launch { scroll.scrollTo(0) }
    }
    Column(Modifier.verticalScroll(scroll)) {
        Title("Recall cards", 28)
        Gap()
        if (card == null) {
            Title("Round complete", 24)
            val review = missed.split(",").mapNotNull { it.toIntOrNull() }.map { deck[it] }
            Meta("You recalled ${deck.size - review.size} of ${deck.size} concepts.")
            Gap()
            Primary("Another round") {
                position = 0
                seed = Random.nextInt()
                missed = ""
            }
            if (review.isNotEmpty()) Section("Revisit these concepts")
            review.forEach { ConceptRow(it, go) }
        } else {
            Meta("CARD ${position + 1} OF ${deck.size}  ·  OpenStax, CC BY 4.0", accent)
            Gap(28)
            Title(card.name, 30)
            Gap()
            if (!revealed) {
                Prose("Explain it in your own words. Can you think of an example?")
                Gap(28)
                Primary("Reveal definition") { revealed = true }
            } else {
                Prose(card.definition)
                Link(card.unit.title) { go(card.unit.key) }
                Primary("I recalled it") { advance() }
                Link("Review at the end") {
                    missed += "$position,"
                    advance()
                }
            }
        }
        Link("Sources & licences") { go("study:credits") }
        Gap(32)
    }
}
