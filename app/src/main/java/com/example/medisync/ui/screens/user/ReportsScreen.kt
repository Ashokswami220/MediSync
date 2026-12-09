package com.example.medisync.ui.screens.user

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.pullRefreshIndicatorTransform
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LoadingIndicatorDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.medisync.R
import com.example.medisync.model.DocumentMetadata
import com.example.medisync.repo.AuthRepository
import com.example.medisync.ui.components.AdConfig.compactAdId
import com.example.medisync.ui.components.AdConfig.richAdId
import com.example.medisync.ui.components.CompactNativeAd
import com.example.medisync.ui.components.CustomToast
import com.example.medisync.ui.components.FoldedDocContainer
import com.example.medisync.ui.components.NotLoggedInState
import com.example.medisync.ui.components.RichNativeAd
import com.example.medisync.ui.components.TopBar
import com.example.medisync.ui.components.VertEmptyReportsState
import com.example.medisync.utils.HapticHelper
import kotlinx.coroutines.delay
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import java.text.SimpleDateFormat
import java.util.Date
import kotlin.time.Duration.Companion.milliseconds


@OptIn(ExperimentalMaterialApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun UserReportsScreen(
    viewModel: ReportsViewModel = koinViewModel(),
    onNavigateToReportDetail: (String, String) -> Unit = { _, _ -> },
    selectedMember: String = "User",
    onMemberSelected: (String) -> Unit = {},
    members: List<String> = listOf("User"),
    onNavigateToLogin: () -> Unit = {}
) {
    val colorScheme = MaterialTheme.colorScheme
    val context = LocalContext.current

    val reportsState by viewModel.reportsState.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.loadDocuments()
    }

    var isSearchActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var showSortMenu by remember { mutableStateOf(false) }
    var selectedSort by remember { mutableStateOf("Newest First") }

    var isRefreshing by remember { mutableStateOf(false) }
    var showToast by remember { mutableStateOf(false) }

    LaunchedEffect(isRefreshing) {
        if (isRefreshing) {
            viewModel.refresh()
            delay(3000.milliseconds)
            isRefreshing = false
            showToast = true
        }
    }

    if (isSearchActive) {
        BackHandler {
            isSearchActive = false
            searchQuery = ""
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colorScheme.background)
    ) {
        TopBar(
            title = stringResource(R.string.reports),
            isSearchActive = isSearchActive,
            searchQuery = searchQuery,
            onSearchActiveChange = { active ->
                isSearchActive = active
                if (active) selectedCategory = "All"
                if (!active) searchQuery = ""
            },
            onSearchQueryChange = { searchQuery = it },
            selectedMember = selectedMember,
            onMemberSelected = onMemberSelected,
            members = members,
            showAllOption = true
        )

        val authRepo: AuthRepository = koinInject()
        val currentUser = authRepo.getCurrentUserSync()
        val isLoggedIn = currentUser != null

        val pullRefreshState = rememberPullRefreshState(
            refreshing = isRefreshing,
            onRefresh = { isRefreshing = true }
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pullRefresh(pullRefreshState)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
            ) {
                ReportsFilterRow(
                    searchQuery = searchQuery,
                    selectedCategory = selectedCategory,
                    onCategorySelected = { selectedCategory = it },
                    showSortMenu = showSortMenu,
                    onShowSortMenuChange = { showSortMenu = it },
                    selectedSort = selectedSort,
                    onSortSelected = { selectedSort = it },
                    colorScheme = colorScheme,
                    context = context
                )

                if (!isLoggedIn) {
                    NotLoggedInState(
                        modifier = Modifier
                            .height(480.dp)
                            .padding(top = 48.dp),
                        onNavigateToLogin = onNavigateToLogin,
                        colorScheme = colorScheme
                    )
                } else {
                    when (val state = reportsState) {
                        is ReportsState.Loading -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(300.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                LoadingIndicator(
                                    modifier = Modifier.size(60.dp),
                                    color = MaterialTheme.colorScheme.secondary,
                                    polygons = LoadingIndicatorDefaults.IndeterminateIndicatorPolygons
                                )
                            }
                        }

                        is ReportsState.Empty -> {
                            VertEmptyReportsState(
                                modifier = Modifier
                                    .height(480.dp)
                                    .padding(top = 48.dp),
                                colorScheme = colorScheme
                            )
                        }

                        is ReportsState.Success -> {
                            val mainUser = members.firstOrNull() ?: "User"
                            val isMainUser = selectedMember == mainUser
                            val otherMembers = members.filter { it != mainUser }

                            val filteredDocuments = state.documents.filter { doc ->
                                val matchesMember = if (selectedMember == "All") {
                                    true
                                } else if (isMainUser) {
                                    !otherMembers.contains(doc.linkedMember)
                                } else {
                                    doc.linkedMember == selectedMember
                                }
                                val matchesSearch =
                                    searchQuery.isBlank() || doc.documentName.contains(
                                        searchQuery, ignoreCase = true
                                    )
                                val matchesCategory = if (selectedCategory == "All") {
                                    true
                                } else {
                                    doc.documentName.contains(selectedCategory, ignoreCase = true)
                                }
                                matchesMember && matchesSearch && matchesCategory
                            }
                                .sortedWith { a, b ->
                                    if (selectedSort == "Oldest First") {
                                        a.uploadedAt.compareTo(b.uploadedAt)
                                    } else {
                                        b.uploadedAt.compareTo(a.uploadedAt)
                                    }
                                }
                            if (filteredDocuments.isEmpty()) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    VertEmptyReportsState(
                                        modifier = Modifier
                                            .height(250.dp)
                                            .padding(top = 48.dp),
                                        colorScheme = colorScheme
                                    )
                                    val containerSize = LocalWindowInfo.current.containerSize
                                    val adHeight = with(LocalDensity.current) {
                                        (containerSize.height * 0.35f).toDp()
                                    }
                                    RichNativeAd(
                                        adUnitId = richAdId,
                                        backgroundColor = colorScheme.surface,
                                        textColor = colorScheme.onSurface,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(adHeight)
                                            .padding(start = 16.dp, end = 16.dp, top = 16.dp)
                                    )
                                }
                            } else {
                                ReportsList(
                                    filteredDocuments = filteredDocuments,
                                    onNavigateToReportDetail = onNavigateToReportDetail,
                                    colorScheme = colorScheme
                                )
                            }
                        }

                        is ReportsState.Error -> {
                            // Show error or empty state
                            VertEmptyReportsState(
                                modifier = Modifier
                                    .height(480.dp)
                                    .padding(top = 48.dp),
                                colorScheme = colorScheme
                            )
                        }
                    }
                }

                // Add padding at the bottom for NavBar
                Spacer(modifier = Modifier.height(120.dp))
            }

            // Custom Pull to Refresh Indicator
            if (pullRefreshState.progress > 0 || isRefreshing) {
                val scale =
                    if (isRefreshing) 1f else (pullRefreshState.progress * 1.2f).coerceIn(0f, 1.2f)
                val alpha = if (isRefreshing) 1f else pullRefreshState.progress.coerceIn(0f, 1f)

                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .pullRefreshIndicatorTransform(pullRefreshState)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            this.alpha = alpha
                        }
                ) {
                    LoadingIndicator(
                        modifier = Modifier.size(60.dp),
                        color = MaterialTheme.colorScheme.secondary,
                        polygons = LoadingIndicatorDefaults.IndeterminateIndicatorPolygons
                    )
                }
            }

            // Custom Toast Overlay
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 120.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                CustomToast(
                    message = "Reports updated",
                    isVisible = showToast,
                    onDismiss = { showToast = false }
                )
            }
        }
    }
}

@Composable
fun ReportsFilterRow(
    searchQuery: String,
    selectedCategory: String,
    onCategorySelected: (String) -> Unit,
    showSortMenu: Boolean,
    onShowSortMenuChange: (Boolean) -> Unit,
    selectedSort: String,
    onSortSelected: (String) -> Unit,
    colorScheme: ColorScheme,
    context: Context
) {
    if (searchQuery.isEmpty()) {
        val categories = listOf("All", "Lab", "Blood", "Others")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Scrolling categories
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                categories.forEach { category ->
                    val isSelected = category == selectedCategory

                    Box(
                        modifier = Modifier
                            .height(36.dp)
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (isSelected) colorScheme.secondary else colorScheme.surface
                            )
                            .border(
                                1.dp,
                                if (isSelected) Color.Transparent else colorScheme.outlineVariant,
                                RoundedCornerShape(50)
                            )
                            .clickable {
                                HapticHelper.trigger(context, HapticHelper.Type.LIGHT)
                                onCategorySelected(category)
                            }
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = category,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isSelected) Color.White else colorScheme.onSurface
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))
            VerticalDivider(
                modifier = Modifier.height(24.dp),
                color = colorScheme.outlineVariant
            )
            Spacer(modifier = Modifier.width(4.dp))

            // Filter Menu
            Box {
                IconButton(onClick = {
                    HapticHelper.trigger(context, HapticHelper.Type.LIGHT)
                    onShowSortMenuChange(true)
                }) {
                    Icon(
                        Icons.Default.FilterAlt,
                        contentDescription = stringResource(R.string.filter),
                        tint = colorScheme.onSurface
                    )
                }
                DropdownMenu(
                    expanded = showSortMenu,
                    onDismissRequest = { onShowSortMenuChange(false) },
                    modifier = Modifier.background(colorScheme.surface)
                ) {
                    listOf("Newest First", "Oldest First").forEach { sortOption ->
                        DropdownMenuItem(
                            text = { Text(sortOption, color = colorScheme.onSurface) },
                            onClick = {
                                HapticHelper.trigger(context, HapticHelper.Type.LIGHT)
                                onSortSelected(sortOption)
                                onShowSortMenuChange(false)
                            },
                            trailingIcon = {
                                if (selectedSort == sortOption) {
                                    Icon(
                                        Icons.Default.Check,
                                        contentDescription = stringResource(R.string.selected),
                                        tint = colorScheme.secondary
                                    )
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}


@Composable
fun ReportsList(
    filteredDocuments: List<DocumentMetadata>,
    onNavigateToReportDetail: (String, String) -> Unit,
    colorScheme: ColorScheme
) {
    val dateFormatter =
        SimpleDateFormat("MMM dd, yyyy", LocalLocale.current.platformLocale)
    val groupFormatter = SimpleDateFormat("MMM yyyy", LocalLocale.current.platformLocale)

    val groupedReports = filteredDocuments.groupBy { doc ->
        groupFormatter.format(Date(doc.uploadedAt))
    }

    val adFrequency = if (filteredDocuments.size > 12) 6 else 4

    var reportIndex = 0

    for ((year, yearReports) in groupedReports) {
        // Section Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colorScheme.surface)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = year,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.onSurface,
                fontSize = 14.sp
            )
            Text(
                text = "${yearReports.size} reports",
                color = colorScheme.onSurfaceVariant,
                fontSize = 12.sp
            )
        }

        if (reportIndex == 0) {
            // Top Ad (placed right after the first header)
            Spacer(modifier = Modifier.height(8.dp))
            CompactNativeAd(
                adUnitId = compactAdId,
                backgroundColor = colorScheme.surface,
                textColor = colorScheme.onSurface,
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .border(1.dp, colorScheme.outlineVariant)
            )
            Spacer(modifier = Modifier.height(6.dp))
        } else {
            Spacer(modifier = Modifier.height(6.dp))
        }

        // Minimal Double-Height Sharp Folded-Corner Document Cards (0dp rounded)
        for (report in yearReports) {
            val isPdf = report.resourceType.equals("raw", ignoreCase = true) ||
                report.fileUrl.contains(".pdf", ignoreCase = true)
            val fileTypeLabel = if (isPdf) "PDF" else "REPORT"
            val formattedDate = dateFormatter.format(Date(report.uploadedAt))
            val memberLabel = report.linkedMember.ifBlank { "Self" }

            FoldedDocContainer(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                foldSize = 20.dp,
                backgroundColor = colorScheme.surface,
                borderColor = colorScheme.outlineVariant
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 148.dp)
                        .clickable {
                            onNavigateToReportDetail(
                                report.documentName, report.fileUrl
                            )
                        }
                        .padding(start = 20.dp, end = 16.dp, top = 22.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Top Row: Minimal Icon + File Type Tag + Chevron
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(colorScheme.secondary.copy(alpha = 0.10f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Description,
                                contentDescription = null,
                                tint = colorScheme.secondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .background(colorScheme.outlineVariant.copy(alpha = 0.25f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = fileTypeLabel,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp,
                                    color = colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = stringResource(R.string.view_details),
                                tint = colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    // Middle: Prominent Clean Report Title
                    Text(
                        text = report.documentName,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 18.sp,
                        lineHeight = 23.sp,
                        color = colorScheme.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    // Bottom Footer: Minimal Hairline + Member & Date
                    Column(modifier = Modifier.fillMaxWidth()) {
                        HorizontalDivider(
                            thickness = 0.75.dp,
                            color = colorScheme.outlineVariant.copy(alpha = 0.55f)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f, fill = false)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PersonOutline,
                                    contentDescription = null,
                                    tint = colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = memberLabel,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.CalendarToday,
                                    contentDescription = null,
                                    tint = colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = formattedDate,
                                    fontSize = 13.sp,
                                    color = colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            reportIndex++
            if (reportIndex % adFrequency == 0) {
                Spacer(modifier = Modifier.height(6.dp))
                CompactNativeAd(
                    adUnitId = compactAdId,
                    backgroundColor = colorScheme.surface,
                    textColor = colorScheme.onSurface,
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .border(1.dp, colorScheme.outlineVariant)
                )
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
}