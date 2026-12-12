package be.sigmadelta.solwallet.ui

import android.content.ClipData
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import be.sigmadelta.solwallet.R
import be.sigmadelta.solwallet.domain.Holding
import be.sigmadelta.solwallet.domain.WalletError
import be.sigmadelta.solwallet.domain.isRetryable
import be.sigmadelta.solwallet.ui.theme.Film
import be.sigmadelta.solwallet.ui.theme.MorganaFonts
import be.sigmadelta.solwallet.ui.theme.Mrg
import be.sigmadelta.solwallet.ui.theme.Sheet
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

private val Gutter = 24.dp
private val TimeOfDay = DateTimeFormatter.ofPattern("HH:mm")

private val Readout = TextStyle(
    fontFamily = MorganaFonts.Readout,
    fontWeight = FontWeight.ExtraBold,
    fontSize = 12.sp,
    lineHeight = 16.sp,
)
private val SheetTitle = TextStyle(
    fontFamily = MorganaFonts.Display,
    fontWeight = FontWeight.SemiBold,
    fontSize = 16.sp,
    lineHeight = 22.sp,
    color = Sheet.Ink,
    fontFeatureSettings = "tnum",
)
private val SheetNote = TextStyle(
    fontFamily = MorganaFonts.Body,
    fontSize = 13.sp,
    lineHeight = 18.sp,
    color = Sheet.Muted,
    fontFeatureSettings = "tnum",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    address: String,
    onRefresh: () -> Unit,
    onTransientErrorShown: () -> Unit,
    modifier: Modifier = Modifier,
    proofAction: (@Composable () -> Unit)? = null,
) {
    val snackbar = remember { SnackbarHostState() }
    val transient = (state as? HomeUiState.Content)?.transientError
    LaunchedEffect(transient) {
        if (transient != null) {
            snackbar.showSnackbar(transient.message())
            onTransientErrorShown()
        }
    }
    Scaffold(
        modifier = modifier,
        containerColor = Film.Black,
        bottomBar = { proofAction?.invoke() },
        snackbarHost = {
            SnackbarHost(snackbar) { data ->
                Snackbar(data, shape = RoundedCornerShape(10.dp), containerColor = Sheet.Ink, contentColor = Sheet.Bone)
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (state) {
                HomeUiState.Loading -> WalletPreview(address) { WalletLoading() }
                is HomeUiState.Error -> WalletPreview(address) { ErrorCard(state.error, onRefresh) }
                is HomeUiState.Content -> {
                    val pull = rememberPullToRefreshState()
                    PullToRefreshBox(
                        isRefreshing = state.isRefreshing,
                        onRefresh = onRefresh,
                        state = pull,
                        modifier = Modifier.fillMaxSize(),
                        indicator = {
                            PullToRefreshDefaults.Indicator(
                                state = pull,
                                isRefreshing = state.isRefreshing,
                                modifier = Modifier.align(Alignment.TopCenter),
                                containerColor = Film.Acid,
                                color = Film.Black,
                            )
                        },
                    ) {
                        Holdings(state, address)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ChallengeHeading() {
    Column(
        Modifier.fillMaxWidth()
            .background(Sheet.Ink)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        Text(
            text = stringResource(R.string.app_name),
            color = Sheet.Bone,
            style = TextStyle(
                fontFamily = MorganaFonts.Display,
                fontWeight = FontWeight.SemiBold,
                fontSize = 23.sp,
                lineHeight = 28.sp,
            ),
            modifier = Modifier.padding(horizontal = Gutter, vertical = 13.dp).semantics { heading() },
        )
        HorizontalDivider(color = Mrg.Brass.copy(alpha = 0.55f))
    }
}

@Composable
internal fun WalletPreview(address: String, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize()
            .background(Film.Black)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Receipt(address, null, Modifier.padding(horizontal = Gutter, vertical = 20.dp))
        content()
        Footer()
    }
}

@Composable
internal fun WalletLoading() {
    CircularProgressIndicator(Modifier.padding(16.dp).size(28.dp), color = Film.Acid)
}

@Composable
private fun Holdings(state: HomeUiState.Content, address: String) {
    LazyColumn(Modifier.fillMaxSize()) {
        item { Hero(state, address) }
        item { Spacer(Modifier.fillMaxWidth().height(8.dp).background(Sheet.Bone)) }
        items(state.portfolio.holdings, key = { it.id }) { HoldingRow(it) }
        item { Spacer(Modifier.fillMaxWidth().height(8.dp).background(Sheet.Bone)) }
        item { Footer() }
    }
}

@Composable
private fun Hero(state: HomeUiState.Content, address: String) {
    val portfolio = state.portfolio
    Column(
        Modifier
            .fillMaxWidth()
            .background(Film.Black)
            .padding(horizontal = Gutter)
            .padding(top = 20.dp, bottom = 28.dp),
    ) {
        TotalBar(formatUsd(portfolio.totalUsd))
        if (portfolio.unpricedCount > 0) {
            val n = portfolio.unpricedCount
            Text(
                text = "Excludes $n unpriced token" + if (n == 1) "" else "s",
                color = Film.Paper,
                style = TextStyle(fontFamily = MorganaFonts.Body, fontSize = 14.sp, lineHeight = 20.sp),
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        Receipt(address, state.lastUpdated, Modifier.padding(top = 20.dp))
    }
}

private val ChromaticOffsets = listOf(
    Film.Cold.copy(alpha = 0.33f) to (-1.5).dp,
    Film.Flare.copy(alpha = 0.4f) to 1.5.dp,
)

@Composable
private fun TotalBar(text: String) {
    val autoSize = TextAutoSize.StepBased(minFontSize = 28.sp, maxFontSize = 64.sp, stepSize = 2.sp)
    val style = TextStyle(
        fontFamily = MorganaFonts.Bar,
        fontWeight = FontWeight.SemiBold,
        fontSize = 64.sp,
        lineHeight = 1.1.em,
        letterSpacing = (-0.01).em,
        fontFeatureSettings = "tnum",
    )
    Box(
        Modifier
            .fillMaxWidth()
            .background(Film.Acid)
            .padding(horizontal = 14.dp, vertical = 2.dp)
            .semantics(mergeDescendants = true) {},
    ) {
        for ((color, dx) in ChromaticOffsets) {
            BasicText(
                text = text,
                style = style.copy(color = color),
                maxLines = 1,
                softWrap = false,
                autoSize = autoSize,
                modifier = Modifier.offset(x = dx).clearAndSetSemantics {},
            )
        }
        BasicText(text = text, style = style.copy(color = Film.Black), maxLines = 1, softWrap = false, autoSize = autoSize)
    }
}

@Composable
private fun Receipt(address: String, lastUpdated: Instant?, modifier: Modifier = Modifier) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    Column(
        modifier
            .fillMaxWidth()
            .border(1.dp, Film.Go)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text("WALLET", style = Readout, color = Film.Go)

        Text(
            text = address,
            color = Film.Acid,
            style = TextStyle(fontFamily = MorganaFonts.Mono, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .clickable(onClickLabel = "Copy wallet address") {
                    scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("Wallet address", address))) }
                }
                .padding(vertical = 2.dp),
        )
        Spacer(Modifier.height(8.dp))
        if (lastUpdated == null) {
            Text("Tap the address to copy", color = Film.Dim, fontSize = 13.sp)
        } else {
            ReceiptRow("UPDATED", TimeOfDay.format(lastUpdated.atZone(ZoneId.systemDefault())))
            ReceiptRow("PRICES", "HELIUS (USDC)")
        }
    }
}

@Composable
private fun ReceiptRow(label: String, value: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        Text(label, style = Readout, color = Film.Go, modifier = Modifier.widthIn(min = 64.dp))
        Text(value, style = Readout, color = Film.Acid)
    }
}

@Composable
private fun HoldingRow(holding: Holding) {
    Column(Modifier.fillMaxWidth().background(Sheet.Bone)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TokenIcon(holding)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(holding.symbol, style = SheetTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(holding.name, style = SheetNote, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(12.dp))
            Column(horizontalAlignment = Alignment.End) {
                val usd = holding.usdValue
                if (usd != null) {
                    Text(formatUsd(usd), style = SheetTitle)
                } else {
                    Text("no price", style = SheetNote.copy(fontSize = 14.sp))
                }
                Text(formatAmount(holding.amount), style = SheetNote, maxLines = 1)
            }
        }
        HorizontalDivider(Modifier.padding(start = Gutter + 48.dp), color = Sheet.Line)
    }
}

@Composable
private fun TokenIcon(holding: Holding) {
    val painter = rememberAsyncImagePainter(holding.imageUrl)
    val image by painter.state.collectAsState()
    Box(
        Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(if (holding.isNative) Mrg.Brass else Sheet.Ink.copy(alpha = 0.06f)),
        contentAlignment = Alignment.Center,
    ) {
        if (image !is AsyncImagePainter.State.Success) {
            Text(
                text = holding.symbol.take(1).uppercase(),
                color = Sheet.Ink,
                style = TextStyle(fontFamily = MorganaFonts.Display, fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
            )
        }
        if (holding.imageUrl != null) {
            Image(painter, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun ErrorCard(error: WalletError, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth().padding(Gutter),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Sheet.Card, contentColor = Sheet.Ink),
        border = BorderStroke(1.dp, Sheet.LineStrong),
    ) {
        Box(Modifier.fillMaxWidth().height(2.dp).background(Mrg.Danger))
        Column(
            Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = propertyNamesInMono(error.message()),
                style = TextStyle(fontFamily = MorganaFonts.Display, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 24.sp),
            )
            if (error.isRetryable) {
                Button(
                    onClick = onRetry,
                    shape = RoundedCornerShape(percent = 50),
                    colors = ButtonDefaults.buttonColors(containerColor = Mrg.Brass, contentColor = Sheet.Ink),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                ) {
                    Text("Retry", style = TextStyle(fontFamily = MorganaFonts.Display, fontWeight = FontWeight.SemiBold, fontSize = 13.sp))
                }
            }
        }
    }
}

internal const val SIGMA_DELTA_URL = "https://sigmadelta.be"

@Composable
private fun Footer() {
    val uriHandler = LocalUriHandler.current
    Column(
        Modifier
            .fillMaxWidth()
            .background(Film.Black)
            .padding(horizontal = Gutter)
            .padding(top = 36.dp, bottom = 24.dp),
    ) {
        Image(
            painter = painterResource(R.drawable.sigma_delta_wordmark),
            contentDescription = "Sigma Delta",
            modifier = Modifier
                .height(36.dp)
                .clickable(onClickLabel = "Open sigmadelta.be") {

                    runCatching { uriHandler.openUri(SIGMA_DELTA_URL) }
                },
        )
        Text(
            text = "Built by Sigma Delta",
            color = Film.Dim,
            style = TextStyle(fontFamily = MorganaFonts.Body, fontSize = 12.sp),
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

private val PropertyNames = listOf("heliusApiKey", "solWalletAddress")

private fun propertyNamesInMono(message: String): AnnotatedString = buildAnnotatedString {
    append(message)
    for (name in PropertyNames) {
        var start = message.indexOf(name)
        while (start >= 0) {
            addStyle(SpanStyle(fontFamily = MorganaFonts.Mono, fontWeight = FontWeight.SemiBold, color = Color.Unspecified), start, start + name.length)
            start = message.indexOf(name, start + name.length)
        }
    }
}

fun WalletError.message(): String = when (this) {
    WalletError.Network -> "No connection"
    WalletError.InvalidApiKey -> "Helius API key is wrong. Fix heliusApiKey and rebuild."
    WalletError.RateLimited -> "Rate limit. Try again soon."
    WalletError.InvalidAddress -> "Wallet address is not valid. Fix solWalletAddress and rebuild."
    is WalletError.Rpc -> "Helius returned an error: $message"
    is WalletError.Unexpected -> message
}
