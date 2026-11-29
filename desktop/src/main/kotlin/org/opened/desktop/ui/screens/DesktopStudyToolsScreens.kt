package org.opened.desktop.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.opened.app.ui.laboratory.InteractiveBiologicalPathwayCanvas
import org.opened.app.ui.laboratory.InteractiveEconomicsMarketCanvas
import org.opened.app.ui.laboratory.InteractiveHistoricalTimelineCanvas
import org.opened.app.ui.laboratory.InteractiveLogicalArgumentMapCanvas
import org.opened.app.ui.laboratory.InteractiveMathPlotCanvas
import org.opened.app.ui.laboratory.InteractivePhysicsSimulationCanvas
import org.opened.app.ui.laboratory.LabCategory
import org.opened.desktop.ui.components.DesktopCard
import org.opened.desktop.ui.components.DesktopPageHeader
import org.opened.desktop.ui.theme.LocalDesktopTokens

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun DesktopInteractiveLabScreen() {
    val tokens = LocalDesktopTokens.current
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    val categories = LabCategory.entries

    Scaffold(containerColor = tokens.canvas) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(tokens.canvas)
        ) {
            DesktopPageHeader(
                title = "Interactive Knowledge Laboratory",
                subtitle = "Hands-on domain simulations across Mathematics, Physics, Economics, Biology, History & Logic"
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = tokens.card,
                    border = BorderStroke(1.dp, tokens.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    PrimaryScrollableTabRow(
                        selectedTabIndex = selectedTabIndex,
                        containerColor = Color.Transparent,
                        edgePadding = 12.dp,
                        divider = {}
                    ) {
                        categories.forEachIndexed { index, cat ->
                            Tab(
                                selected = selectedTabIndex == index,
                                onClick = { selectedTabIndex = index },
                                text = {
                                    Text(
                                        text = "${cat.icon} ${cat.label}",
                                        fontWeight = if (selectedTabIndex == index) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selectedTabIndex == index) tokens.accent else tokens.textMuted
                                    )
                                }
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    DesktopCard(
                        modifier = Modifier.widthIn(max = 980.dp).fillMaxWidth(),
                        contentPadding = 22.dp
                    ) {
                        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                            when (categories[selectedTabIndex]) {
                                LabCategory.MATH -> InteractiveMathPlotCanvas()
                                LabCategory.PHYSICS -> InteractivePhysicsSimulationCanvas()
                                LabCategory.ECONOMICS -> InteractiveEconomicsMarketCanvas()
                                LabCategory.BIOLOGY -> InteractiveBiologicalPathwayCanvas()
                                LabCategory.HISTORY -> InteractiveHistoricalTimelineCanvas()
                                LabCategory.LOGIC -> InteractiveLogicalArgumentMapCanvas()
                            }
                        }
                    }
                }
            }
        }
    }
}
