package com.example.ui.diary

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

private val ReorderSurface = Color(0xFF141416)
private val ReorderButtonBg = Color(0xFF1E1E22)
private val ReorderWhite = Color(0xFFFFFFFF)
private val ReorderGrey = Color(0xFF8E8E93)
private val ReorderBlue = Color(0xFF2F80ED)

/**
 * Compact numbered thumbnail strip with Left/Right controls for reordering journal photos.
 */
@Composable
fun DiaryPhotoReorderStrip(
    imageModels: List<Any>,
    currentIndex: Int,
    onSelectIndex: (Int) -> Unit,
    onMovePhoto: (fromIndex: Int, toIndex: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (imageModels.size <= 1) return

    val safeIndex = currentIndex.coerceIn(0, imageModels.lastIndex)
    val canMoveLeft = safeIndex > 0
    val canMoveRight = safeIndex < imageModels.lastIndex
    val listState = rememberLazyListState()

    LaunchedEffect(safeIndex) {
        listState.animateScrollToItem(safeIndex)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(58.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(ReorderSurface)
            .padding(horizontal = 4.dp)
            .testTag("photo_reorder_strip"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Move earlier (left) button with full 48.dp touch target
        Box(
            modifier = Modifier
                .size(48.dp)
                .clickable(
                    enabled = canMoveLeft,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {
                    onMovePhoto(safeIndex, safeIndex - 1)
                }
                .testTag("photo_reorder_left_button"),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(if (canMoveLeft) ReorderButtonBg else ReorderButtonBg.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                    contentDescription = "Move photo earlier",
                    tint = if (canMoveLeft) ReorderWhite else ReorderGrey.copy(alpha = 0.4f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        // Scrollable numbered thumbnails
        LazyRow(
            state = listState,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 4.dp),
        ) {
            itemsIndexed(imageModels) { idx, model ->
                val isSelected = idx == safeIndex
                val isCover = idx == 0
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) ReorderBlue else Color.Transparent,
                            shape = RoundedCornerShape(10.dp),
                        )
                        .clickable { onSelectIndex(idx) }
                        .testTag("photo_reorder_thumb_$idx"),
                ) {
                    AsyncImage(
                        model = model,
                        contentDescription = "Photo ${idx + 1}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(2.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isCover) ReorderBlue else Color(0xCC000000))
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${idx + 1}",
                            color = ReorderWhite,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        // Move later (right) button with full 48.dp touch target
        Box(
            modifier = Modifier
                .size(48.dp)
                .clickable(
                    enabled = canMoveRight,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {
                    onMovePhoto(safeIndex, safeIndex + 1)
                }
                .testTag("photo_reorder_right_button"),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(if (canMoveRight) ReorderButtonBg else ReorderButtonBg.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = "Move photo later",
                    tint = if (canMoveRight) ReorderWhite else ReorderGrey.copy(alpha = 0.4f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/**
 * Top-left badge overlay inside the photo carousel showing order position and a one-tap "Set #1" action.
 */
@Composable
fun DiaryPhotoOrderBadgeOverlay(
    currentIndex: Int,
    totalCount: Int,
    onMakeCover: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (totalCount <= 1) return
    val safeIndex = currentIndex.coerceIn(0, totalCount - 1)
    val isCover = safeIndex == 0

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clickable(
                enabled = !isCover,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onMakeCover,
            )
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .testTag("photo_order_badge"),
        contentAlignment = Alignment.TopStart,
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(if (isCover) ReorderBlue.copy(alpha = 0.88f) else Color(0xBB000000))
                .padding(horizontal = 9.dp, vertical = 4.dp),
        ) {
            Text(
                text = if (isCover) "Cover • 1/$totalCount" else "${safeIndex + 1}/$totalCount • Set #1",
                color = ReorderWhite,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
