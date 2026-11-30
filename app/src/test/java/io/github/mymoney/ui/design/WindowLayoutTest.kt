package io.github.mymoney.ui.design

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WindowLayoutTest {

    @Test
    fun phoneCompactLayoutPreservesExistingSingleColumnBehavior() {
        val layout = computeWindowLayout(widthDp = 412, heightDp = 915, smallestWidthDp = 412)
        assertEquals(AbWindowWidthClass.COMPACT, layout.widthClass)
        assertEquals(AbWindowHeightClass.EXPANDED, layout.heightClass)
        assertFalse(layout.isTabletDevice)
        assertFalse(layout.useSidebarNavigation)
        assertFalse(layout.useDualPane)
        assertFalse(layout.useCappedBottomDock)
        assertFalse(layout.useCenteredConfirmCard)
        assertFalse(layout.useDualColumnConfirmSheet)
        assertEquals(560.dp, layout.singleColumnMaxWidth)
    }

    @Test
    fun xiaomiPad8ProPortraitUsesMediumCappedDockAndCenteredConfirmCard() {
        val layout = computeWindowLayout(widthDp = 748, heightDp = 1120, smallestWidthDp = 748)
        assertEquals(AbWindowWidthClass.MEDIUM, layout.widthClass)
        assertEquals(AbWindowHeightClass.EXPANDED, layout.heightClass)
        assertTrue(layout.isTabletDevice)
        assertFalse(layout.useSidebarNavigation)
        assertFalse(layout.useDualPane)
        assertTrue(layout.useCappedBottomDock)
        assertTrue(layout.useCenteredConfirmCard)
        assertFalse(layout.useDualColumnConfirmSheet)
        assertEquals(660.dp, layout.singleColumnMaxWidth)
    }

    @Test
    fun xiaomiPad8ProLandscapeUsesExpandedSidebarDualPaneAndDualColumnSheet() {
        val layout = computeWindowLayout(widthDp = 1120, heightDp = 748, smallestWidthDp = 748)
        assertEquals(AbWindowWidthClass.EXPANDED, layout.widthClass)
        assertEquals(AbWindowHeightClass.MEDIUM, layout.heightClass)
        assertTrue(layout.isTabletDevice)
        assertTrue(layout.useSidebarNavigation)
        assertTrue(layout.useDualPane)
        assertFalse(layout.useCappedBottomDock)
        assertTrue(layout.useCenteredConfirmCard)
        assertTrue(layout.useDualColumnConfirmSheet)
        assertEquals(1180.dp, layout.wideContentMaxWidth)
    }

    @Test
    fun narrowSplitScreenDropsBackToCompactWithoutSidebar() {
        val layout = computeWindowLayout(widthDp = 520, heightDp = 748, smallestWidthDp = 520)
        assertEquals(AbWindowWidthClass.COMPACT, layout.widthClass)
        assertFalse(layout.isTabletDevice)
        assertFalse(layout.useSidebarNavigation)
        assertFalse(layout.useDualPane)
        assertFalse(layout.useCappedBottomDock)
        assertFalse(layout.useCenteredConfirmCard)
        assertFalse(layout.useDualColumnConfirmSheet)
    }

    @Test
    fun shortLandscapeKeepsSidebarAndDualPaneWhileFallingBackFromDualColumnSheet() {
        val layout = computeWindowLayout(widthDp = 900, heightDp = 440, smallestWidthDp = 440)
        assertEquals(AbWindowWidthClass.EXPANDED, layout.widthClass)
        assertEquals(AbWindowHeightClass.COMPACT, layout.heightClass)
        assertTrue(layout.useSidebarNavigation)
        assertTrue(layout.useDualPane)
        assertTrue(layout.useCenteredConfirmCard)
        assertFalse(layout.useDualColumnConfirmSheet)
    }

    @Test
    fun dockCapsuleWidthCapsOnTabletWhileMatchingMarginsOnPhone() {
        val phoneWidth = computeDockCapsuleWidthPx(hostWidthPx = 1080, sideMarginPx = 54, maxCapsuleWidthPx = 1350)
        assertEquals(972, phoneWidth)

        val tabletWidth = computeDockCapsuleWidthPx(hostWidthPx = 2244, sideMarginPx = 54, maxCapsuleWidthPx = 1350)
        assertEquals(1350, tabletWidth)
    }
}
