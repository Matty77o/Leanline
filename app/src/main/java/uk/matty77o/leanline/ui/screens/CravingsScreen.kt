package uk.matty77o.leanline.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.Route
import uk.matty77o.leanline.ui.SubPage
import uk.matty77o.leanline.ui.mealForNow

private val gameSymbols = listOf("🍓", "🍉", "🍌", "🍇", "🥝", "🍍", "🍒", "🥑", "🥕", "🥨", "🧀", "🥪")

@Composable
fun CravingsScreen() {
    val nav = LocalNav.current
    var round by remember { mutableIntStateOf(1) }
    val pairCount = 8 + ((round - 1).coerceAtMost(2) * 2)
    val cards = remember(round) {
        mutableStateListOf<String>().apply {
            addAll(gameSymbols.take(pairCount).flatMap { listOf(it, it) }.shuffled())
        }
    }
    val matched = remember(round) { mutableStateListOf<Int>() }
    val flipped = remember(round) { mutableStateListOf<Int>() }
    var moves by remember(round) { mutableIntStateOf(0) }
    var mismatchKey by remember(round) { mutableIntStateOf(0) }

    LaunchedEffect(mismatchKey) {
        if (mismatchKey > 0) {
            delay(800)
            flipped.clear()
        }
    }

    var game by remember { androidx.compose.runtime.mutableStateOf<SnackGame?>(null) }
    androidx.activity.compose.BackHandler(enabled = game != null) { game = null }
    SubPage(game?.title ?: "Snack games", { if (game != null) game = null else nav.pop() },
        if (game == null) "Quick games for a craving moment. Just for fun: food is never a failure." else null, look = uk.matty77o.leanline.ui.Tools.SnackGames) {
        if (game == null) item(key = "hub") { SnackGamesHub { game = it } }
        else if (game != SnackGame.MATCH) item(key = "game_${game!!.name}") { SnackGameCard(game!!) }
        if (game == SnackGame.MATCH) item {
            AppCard {
                CardTitle("Snack Match", "Round $round")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Pairs: ${matched.size / 2} / $pairCount", style = MaterialTheme.typography.titleMedium)
                    Text("Moves: $moves", style = MaterialTheme.typography.titleMedium)
                    Text("Score: ${(matched.size / 2) * 100}", style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    if (matched.size == cards.size) "Brilliant! You found every pair." else "Turn over two cards and find matching pairs. The cards hide until you find their match.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 12.dp, bottom = 14.dp)
                )
                cards.indices.toList().chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { index ->
                            val isMatched = index in matched
                            val isFaceUp = isMatched || index in flipped
                            Box(
                                Modifier.weight(1f).aspectRatio(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(
                                        if (isMatched) MaterialTheme.colorScheme.tertiaryContainer
                                        else if (isFaceUp) MaterialTheme.colorScheme.secondaryContainer
                                        else MaterialTheme.colorScheme.primary
                                    )
                                    .clickable(enabled = !isMatched && index !in flipped && flipped.size < 2 && matched.size < cards.size) {
                                        flipped.add(index)
                                        if (flipped.size == 2) {
                                            moves++
                                            if (cards[flipped[0]] == cards[flipped[1]]) {
                                                matched.addAll(flipped)
                                                flipped.clear()
                                            } else {
                                                mismatchKey++
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(if (isFaceUp) cards[index] else "?", style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                            }
                        }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                if (matched.size == cards.size) {
                    Text("Round complete · ${(matched.size / 2) * 100} points", style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(vertical = 8.dp))
                    uk.matty77o.leanline.ui.PillButton(onClick = { round = if (round >= 3) 1 else round + 1 }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (round < 3) "Play a harder round" else "Play again")
                    }
                } else {
                    uk.matty77o.leanline.ui.OutlinePillButton(onClick = { round = if (round >= 3) 1 else round + 1 }, modifier = Modifier.fillMaxWidth()) {
                        Text("Skip to next round")
                    }
                }
                Note("No calorie scores, streak penalties or rewards for not eating. This is just a distraction game.")
            }
        }
        item {
            AppCard {
                CardTitle("Still hungry?")
                Text("If this is physical hunger, have something satisfying. You don't need to finish the game or earn food first.",
                    style = MaterialTheme.typography.bodyMedium)
                uk.matty77o.leanline.ui.PillButton(onClick = { nav.push(Route.AddFood(mealForNow(), Dates.today())) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Log food or a snack")
                }
            }
        }
    }
}
