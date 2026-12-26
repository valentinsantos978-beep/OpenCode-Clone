package com.opencode.clone

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.random.Random

/** Cor a partir de RGB em hexadecimal (sem alpha). */
private fun hex(v: Long): Color = Color(0xFF000000L or v)

/** Setas de toque: 88x52 dp, boa área de toque. */
@Composable
private fun DPad(onDir: (Int, Int) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FilledTonalButton(onClick = { onDir(0, -1) }, modifier = Modifier.size(88.dp, 52.dp)) { Text("▲") }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilledTonalButton(onClick = { onDir(-1, 0) }, modifier = Modifier.size(88.dp, 52.dp)) { Text("◀") }
            FilledTonalButton(onClick = { onDir(0, 1) }, modifier = Modifier.size(88.dp, 52.dp)) { Text("▼") }
            FilledTonalButton(onClick = { onDir(1, 0) }, modifier = Modifier.size(88.dp, 52.dp)) { Text("▶") }
        }
    }
}

/** Converte um arrasto em direção (dx, dy) quando passa do limiar. */
private fun swipeDir(acc: Offset): Pair<Int, Int>? {
    if (abs(acc.x) < 24f && abs(acc.y) < 24f) return null
    return if (abs(acc.x) > abs(acc.y)) {
        (if (acc.x > 0) 1 else -1) to 0
    } else {
        0 to (if (acc.y > 0) 1 else -1)
    }
}

// ---------------------------------------------------------------- Snake

private const val GRID = 16

private fun spawnFood(body: List<Pair<Int, Int>>): Pair<Int, Int> {
    while (true) {
        val p = Random.nextInt(GRID) to Random.nextInt(GRID)
        if (p !in body) return p
    }
}

@Composable
fun SnakeGame() {
    var body by remember { mutableStateOf(listOf(8 to 8, 7 to 8, 6 to 8)) }
    var dir by remember { mutableStateOf(1 to 0) }
    var nextDir by remember { mutableStateOf(1 to 0) }
    var food by remember { mutableStateOf(12 to 8) }
    var score by remember { mutableIntStateOf(0) }
    var over by remember { mutableStateOf(false) }
    var acc by remember { mutableStateOf(Offset.Zero) }

    fun reset() {
        body = listOf(8 to 8, 7 to 8, 6 to 8)
        dir = 1 to 0
        nextDir = 1 to 0
        score = 0
        over = false
        food = spawnFood(body)
    }

    fun turn(d: Pair<Int, Int>) {
        // impede inverter 180 graus
        if (d.first + dir.first == 0 && d.second + dir.second == 0) return
        nextDir = d
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay((160 - score * 0.8).toLong().coerceAtLeast(75L))
            if (!over) {
                dir = nextDir
                val h = body.first()
                val nh = (h.first + dir.first) to (h.second + dir.second)
                if (nh.first < 0 || nh.second < 0 || nh.first >= GRID || nh.second >= GRID || nh in body) {
                    over = true
                } else {
                    val ate = nh == food
                    body = listOf(nh) + (if (ate) body else body.dropLast(1))
                    if (ate) {
                        score += 10
                        food = spawnFood(body)
                    }
                }
            }
        }
    }

    Text("🐍 Pontos: $score", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val boardSize = minOf(maxWidth, 300.dp)
        Canvas(
            Modifier
                .size(boardSize)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF1D1B20))
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { acc = Offset.Zero },
                        onDrag = { change, amount ->
                            change.consume()
                            acc += amount
                            val d = swipeDir(acc)
                            if (d != null) {
                                turn(d)
                                acc = Offset.Zero
                            }
                        },
                    )
                },
        ) {
            val cell = this.size.width / GRID
            drawRoundRect(
                color = Color(0xFFF2B8B5),
                topLeft = Offset(food.first * cell + 2f, food.second * cell + 2f),
                size = Size(cell - 4f, cell - 4f),
                cornerRadius = CornerRadius(8f),
            )
            body.forEachIndexed { i, cellPos ->
                drawRoundRect(
                    color = if (i == 0) Color(0xFFD0BCFF) else Color(0xFF7F67BE),
                    topLeft = Offset(cellPos.first * cell + 1f, cellPos.second * cell + 1f),
                    size = Size(cell - 2f, cell - 2f),
                    cornerRadius = CornerRadius(6f),
                )
            }
        }
    }

    if (over) {
        Text("💥 Fim de jogo!", color = hex(0xF2B8B5), style = MaterialTheme.typography.titleMedium)
        Button(onClick = { reset() }) { Text("Jogar de novo") }
    } else {
        Text(
            "Deslize na tela para virar",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    DPad { x, y -> turn(x to y) }
}

// ---------------------------------------------------------------- 2048

/** Desliza uma linha de 4 e junta iguais. Devolve nova linha e pontos ganhos. */
private fun slideLine(v: IntArray): Pair<IntArray, Int> {
    val nums = v.filter { it != 0 }
    val out = IntArray(4)
    var gain = 0
    var i = 0
    var n = 0
    while (i < nums.size) {
        if (i + 1 < nums.size && nums[i] == nums[i + 1]) {
            val s = nums[i] * 2
            out[n] = s
            gain += s
            i += 2
        } else {
            out[n] = nums[i]
            i += 1
        }
        n++
    }
    return out to gain
}

/** Move o tabuleiro 4x4 (índice = linha*4 + coluna). */
private fun moveBoard(board: IntArray, dx: Int, dy: Int): Triple<IntArray, Int, Boolean> {
    val res = board.copyOf()
    var gain = 0
    for (i in 0 until 4) {
        val idx = IntArray(4) { k ->
            val step = if (dx < 0 || dy < 0) k else 3 - k
            if (dx != 0) i * 4 + step else step * 4 + i
        }
        val (out, g) = slideLine(IntArray(4) { board[idx[it]] })
        gain += g
        for (k in 0 until 4) res[idx[k]] = out[k]
    }
    return Triple(res, gain, !res.contentEquals(board))
}

private fun spawnTile(board: IntArray): IntArray {
    val empty = board.indices.filter { board[it] == 0 }
    if (empty.isEmpty()) return board
    val res = board.copyOf()
    res[empty[Random.nextInt(empty.size)]] = if (Random.nextInt(10) == 0) 4 else 2
    return res
}

private fun canMove(b: IntArray): Boolean {
    for (r in 0 until 4) for (c in 0 until 4) {
        val v = b[r * 4 + c]
        if (v == 0) return true
        if (c + 1 < 4 && b[r * 4 + c + 1] == v) return true
        if (r + 1 < 4 && b[(r + 1) * 4 + c] == v) return true
    }
    return false
}

private val TILE_COLORS = longArrayOf(
    0x2B2930, 0xEADDFF, 0xE8DEF8, 0xD0BCFF, 0xB69DF8, 0x9A82DB,
    0x7F67BE, 0x6750A4, 0x4F378B, 0xEFB8C8, 0xF2B8B5, 0xFFD8E4,
)

@Composable
fun Game2048() {
    var board by remember { mutableStateOf(spawnTile(spawnTile(IntArray(16)))) }
    var score by remember { mutableIntStateOf(0) }
    var over by remember { mutableStateOf(false) }
    var acc by remember { mutableStateOf(Offset.Zero) }

    fun shift(dx: Int, dy: Int) {
        if (over) return
        val (nb, gain, moved) = moveBoard(board, dx, dy)
        if (moved) {
            score += gain
            val next = spawnTile(nb)
            board = next
            if (!canMove(next)) over = true
        }
    }

    Text(
        "🔢 2048 · Pontos: $score",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
    )

    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { acc = Offset.Zero },
                    onDrag = { change, amount ->
                        change.consume()
                        acc += amount
                        val d = swipeDir(acc)
                        if (d != null) {
                            shift(d.first, d.second)
                            acc = Offset.Zero
                        }
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        val boardSize: Dp = minOf(maxWidth, 300.dp)
        val gap = 8.dp
        val cell: Dp = (boardSize - gap * 5) / 4
        Column(
            Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF1D1B20))
                .padding(gap),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            for (r in 0 until 4) {
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    for (c in 0 until 4) {
                        val v = board[r * 4 + c]
                        val k = if (v == 0) 0 else (Integer.numberOfTrailingZeros(v) + 1).coerceAtMost(11)
                        Box(
                            Modifier
                                .size(cell)
                                .clip(RoundedCornerShape(12.dp))
                                .background(hex(TILE_COLORS[k])),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (v != 0) {
                                Text(
                                    v.toString(),
                                    fontSize = if (v >= 1000) 20.sp else 28.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (k <= 2) hex(0x322F35) else hex(0x1C1B1F),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (over) {
        Text("Fim de jogo!", color = hex(0xF2B8B5), style = MaterialTheme.typography.titleMedium)
    } else {
        Text(
            "Deslize para juntar os números iguais",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Button(onClick = {
        board = spawnTile(spawnTile(IntArray(16)))
        score = 0
        over = false
    }) { Text("Novo jogo") }
    DPad { x, y -> shift(x, y) }
}

// ---------------------------------------------------------------- Jogo da velha

private val LINES = arrayOf(
    intArrayOf(0, 1, 2), intArrayOf(3, 4, 5), intArrayOf(6, 7, 8),
    intArrayOf(0, 3, 6), intArrayOf(1, 4, 7), intArrayOf(2, 5, 8),
    intArrayOf(0, 4, 8), intArrayOf(2, 4, 6),
)

private fun winner(b: IntArray): Int {
    for (l in LINES) {
        val v = b[l[0]]
        if (v != 0 && v == b[l[1]] && v == b[l[2]]) return v
    }
    return 0
}

/** Minimax: a IA (2) joga sem erro. Humano = 1. */
private fun minimax(b: IntArray, ai: Boolean, depth: Int): Int {
    val w = winner(b)
    if (w == 2) return 10 - depth
    if (w == 1) return depth - 10
    if (b.all { it != 0 }) return 0
    var best = if (ai) Int.MIN_VALUE else Int.MAX_VALUE
    for (i in 0 until 9) {
        if (b[i] == 0) {
            b[i] = if (ai) 2 else 1
            val s = minimax(b, !ai, depth + 1)
            b[i] = 0
            best = if (ai) maxOf(best, s) else minOf(best, s)
        }
    }
    return best
}

private fun bestMove(b: IntArray): Int {
    var best = Int.MIN_VALUE
    var move = -1
    val c = b.copyOf()
    for (i in 0 until 9) {
        if (c[i] == 0) {
            c[i] = 2
            val s = minimax(c, false, 1)
            c[i] = 0
            if (s > best) {
                best = s
                move = i
            }
        }
    }
    return move
}

@Composable
fun TicTacGame() {
    var board by remember { mutableStateOf(IntArray(9)) }
    var msg by remember { mutableStateOf("Sua vez (X)") }
    var over by remember { mutableStateOf(false) }

    fun finished(b: IntArray): Boolean {
        val w = winner(b)
        return when {
            w == 1 -> { msg = "Você venceu! 🎉"; true }
            w == 2 -> { msg = "A IA venceu 🤖"; true }
            b.all { it != 0 } -> { msg = "Empate 🤝"; true }
            else -> false
        }
    }

    fun play(i: Int) {
        if (over || board[i] != 0) return
        val b = board.copyOf()
        b[i] = 1
        if (finished(b)) {
            board = b
            over = true
            return
        }
        b[bestMove(b)] = 2
        board = b
        if (finished(b)) over = true else msg = "Sua vez (X)"
    }

    Text(msg, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val boardSize = minOf(maxWidth, 300.dp)
        val gap = 8.dp
        val cell = (boardSize - gap * 2) / 3
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            for (r in 0 until 3) {
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    for (c in 0 until 3) {
                        val i = r * 3 + c
                        Box(
                            Modifier
                                .size(cell)
                                .clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                .clickable { play(i) },
                            contentAlignment = Alignment.Center,
                        ) {
                            val sym = when (board[i]) { 1 -> "X"; 2 -> "O"; else -> "" }
                            Text(
                                sym,
                                fontSize = (cell.value * 0.45f).sp,
                                fontWeight = FontWeight.Bold,
                                color = if (board[i] == 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                            )
                        }
                    }
                }
            }
        }
    }

    Button(onClick = {
        board = IntArray(9)
        msg = "Sua vez (X)"
        over = false
    }) { Text("Reiniciar") }
}

// ---------------------------------------------------------------- Teste de reação

private sealed interface Phase {
    data object Idle : Phase
    data object Waiting : Phase
    data object Ready : Phase
    data object Early : Phase
    data class Done(val ms: Long) : Phase
}

@Composable
fun ReactionGame() {
    var phase by remember { mutableStateOf<Phase>(Phase.Idle) }
    var readyAt by remember { mutableLongStateOf(0L) }
    var best by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(phase) {
        if (phase == Phase.Waiting) {
            delay(Random.nextLong(1500L, 4500L))
            if (phase == Phase.Waiting) {
                readyAt = System.nanoTime()
                phase = Phase.Ready
            }
        }
    }

    val target = when (phase) {
        Phase.Idle -> MaterialTheme.colorScheme.secondaryContainer
        Phase.Waiting -> Color(0xFF8C1D18)
        Phase.Ready -> Color(0xFF1E7A3E)
        Phase.Early -> Color(0xFF8A5A00)
        is Phase.Done -> MaterialTheme.colorScheme.primaryContainer
    }
    val bg by animateColorAsState(target, label = "reaction")
    val text = when (val p = phase) {
        Phase.Idle -> "Toque para começar"
        Phase.Waiting -> "Espere ficar verde..."
        Phase.Ready -> "TOQUE AGORA!"
        Phase.Early -> "Cedo demais! Toque para repetir"
        is Phase.Done -> "${p.ms} ms\ntoque para repetir"
    }

    best?.let { Text("Melhor tempo: $it ms", style = MaterialTheme.typography.titleMedium) }

    Box(
        Modifier
            .fillMaxWidth()
            .height(260.dp)
            .clip(RoundedCornerShape(32.dp))
            .background(bg)
            .clickable {
                when (phase) {
                    Phase.Waiting -> phase = Phase.Early
                    Phase.Ready -> {
                        val ms = (System.nanoTime() - readyAt) / 1_000_000L
                        best = best?.let { minOf(it, ms) } ?: ms
                        phase = Phase.Done(ms)
                    }
                    else -> phase = Phase.Waiting
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            color = Color.White,
        )
    }
}

// ---------------------------------------------------------------- Memória

private val SYMS = listOf("🍎", "🍌", "🍇", "🍓", "🍒", "🍍", "🥝", "🍉")

@Composable
fun MemoryGame() {
    var deck by remember { mutableStateOf((SYMS + SYMS).shuffled()) }
    var open by remember { mutableStateOf(listOf<Int>()) }
    var matched by remember { mutableStateOf(setOf<Int>()) }
    var moves by remember { mutableIntStateOf(0) }

    LaunchedEffect(open) {
        if (open.size == 2) {
            delay(800)
            val a = open[0]
            val b = open[1]
            if (deck[a] == deck[b]) matched = matched + setOf(a, b)
            open = emptyList()
            moves++
        }
    }

    Text("Jogadas: $moves", style = MaterialTheme.typography.titleMedium)
    if (matched.size == 16) {
        Text("🏆 Você venceu!", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    }

    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val boardSize = minOf(maxWidth, 300.dp)
        val gap = 8.dp
        val cell = (boardSize - gap * 3) / 4
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            for (r in 0 until 4) {
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    for (c in 0 until 4) {
                        val i = r * 4 + c
                        val shown = i in open || i in matched
                        val fill = when {
                            i in matched -> Color(0xFF2E6B46)
                            shown -> MaterialTheme.colorScheme.primaryContainer
                            else -> MaterialTheme.colorScheme.surfaceContainerHighest
                        }
                        Box(
                            Modifier
                                .size(cell)
                                .clip(RoundedCornerShape(16.dp))
                                .background(fill)
                                .clickable(enabled = !shown && open.size < 2) {
                                    open = open + i
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                if (shown) deck[i] else "❔",
                                fontSize = (cell.value * 0.42f).sp,
                            )
                        }
                    }
                }
            }
        }
    }

    Button(onClick = {
        deck = (SYMS + SYMS).shuffled()
        open = emptyList()
        matched = emptySet()
        moves = 0
    }) { Text("Novo jogo") }
}
