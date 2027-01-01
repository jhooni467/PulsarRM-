package com.pulsarrm.nativeplayer.ui

// Generado por tools/icons/generar.py: no editar a mano.

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Familia de iconos de Pulsar RM: trazo grueso, puntas y uniones redondeadas, cuadrícula de 24. */
object PulsarIcons {
    private fun icon(name: String, stroke: String, fill: String, width: Float = 2.6f): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            val ink = SolidColor(Color.Black)
            if (fill.isNotEmpty()) addPath(addPathNodes(fill), fill = ink, stroke = ink, strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
            if (stroke.isNotEmpty()) addPath(addPathNodes(stroke), stroke = ink, strokeLineWidth = width,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        }.build()

    val PlayArrow: ImageVector by lazy { icon("PlayArrow", "", "M8 5.5L18.5 12L8 18.5Z") }
    val Pause: ImageVector by lazy { icon("Pause", "M8.3 6V18M15.7 6V18", "", 3.8f) }
    val SkipNext: ImageVector by lazy { icon("SkipNext", "M18.3 6V18", "M5.5 6.5L14.2 12L5.5 17.5Z") }
    val SkipPrevious: ImageVector by lazy { icon("SkipPrevious", "M5.7 6V18", "M18.5 6.5L9.8 12L18.5 17.5Z") }
    val Shuffle: ImageVector by lazy { icon("Shuffle", "M3.5 7H6.5C11 7 12.5 17 17 17H19.8M3.5 17H6.5C8.3 17 9.5 15.6 10.4 14.1M13.4 9.9C14.3 8.4 15.4 7 17 7H19.8M17.8 4.6L20.4 7L17.8 9.4M17.8 14.6L20.4 17L17.8 19.4", "") }
    val Repeat: ImageVector by lazy { icon("Repeat", "M4.8 11V10.5C4.8 8.3 6.4 6.6 8.6 6.6H18M15.6 3.8L18.4 6.6L15.6 9.4M19.2 13V13.5C19.2 15.7 17.6 17.4 15.4 17.4H6M8.4 14.6L5.6 17.4L8.4 20.2", "") }
    val RepeatOne: ImageVector by lazy { icon("RepeatOne", "M4.8 11V10.5C4.8 8.3 6.4 6.6 8.6 6.6H18M15.6 3.8L18.4 6.6L15.6 9.4M19.2 13V13.5C19.2 15.7 17.6 17.4 15.4 17.4H6M8.4 14.6L5.6 17.4L8.4 20.2M11 10.8L12.5 9.9V14.3", "") }
    val Favorite: ImageVector by lazy { icon("Favorite", "", "M12 19.5C7 15.8 3.8 12.8 3.8 9.2C3.8 6.8 5.7 5 8 5C9.7 5 11.2 6 12 7.4C12.8 6 14.3 5 16 5C18.3 5 20.2 6.8 20.2 9.2C20.2 12.8 17 15.8 12 19.5Z") }
    val FavoriteBorder: ImageVector by lazy { icon("FavoriteBorder", "M12 19.5C7 15.8 3.8 12.8 3.8 9.2C3.8 6.8 5.7 5 8 5C9.7 5 11.2 6 12 7.4C12.8 6 14.3 5 16 5C18.3 5 20.2 6.8 20.2 9.2C20.2 12.8 17 15.8 12 19.5Z", "") }
    val ArrowBack: ImageVector by lazy { icon("ArrowBack", "M14.8 5L8 12L14.8 19", "", 2.9f) }
    val ChevronRight: ImageVector by lazy { icon("ChevronRight", "M9.2 5L16 12L9.2 19", "", 2.9f) }
    val KeyboardArrowDown: ImageVector by lazy { icon("KeyboardArrowDown", "M5 9L12 15.8L19 9", "", 2.9f) }
    val Tune: ImageVector by lazy { icon("Tune", "M4 7H10M16.5 7H20M4 17H7.5M14 17H20M10.6 7C10.6 5.56 11.76 4.4 13.2 4.4C14.64 4.4 15.799999999999999 5.56 15.799999999999999 7C15.799999999999999 8.44 14.64 9.6 13.2 9.6C11.76 9.6 10.6 8.44 10.6 7ZM8.200000000000001 17C8.200000000000001 15.56 9.36 14.4 10.8 14.4C12.24 14.4 13.4 15.56 13.4 17C13.4 18.44 12.24 19.6 10.8 19.6C9.36 19.6 8.200000000000001 18.44 8.200000000000001 17Z", "") }
    val QueueMusic: ImageVector by lazy { icon("QueueMusic", "M4 6.5H14.5M4 11.5H14.5M4 16.5H9M18.6 16.5V8L21 9.6", "M14.399999999999999 17C14.399999999999999 15.90 15.30 15 16.4 15C17.50 15 18.4 15.90 18.4 17C18.4 18.10 17.50 19 16.4 19C15.30 19 14.399999999999999 18.10 14.399999999999999 17Z") }
    val PlaylistPlay: ImageVector by lazy { icon("PlaylistPlay", "M4 6.5H18M4 11.5H18M4 16.5H9.5", "M14.5 14.3L19.8 17.4L14.5 20.5Z") }
    val GraphicEq: ImageVector by lazy { icon("GraphicEq", "M4 10.2V13.8M8 6.5V17.5M12 3.8V20.2M16 7.5V16.5M20 10.2V13.8", "") }
    val TextFields: ImageVector by lazy { icon("TextFields", "M6 4.5H18Q21 4.5 21 7.5V14Q21 17 18 17H11L6.5 20.5V17H6Q3 17 3 14V7.5Q3 4.5 6 4.5ZM8 9.2H16M8 12.8H13", "") }
    val Person: ImageVector by lazy { icon("Person", "M8.3 8C8.3 5.96 9.96 4.3 12 4.3C14.04 4.3 15.7 5.96 15.7 8C15.7 10.04 14.04 11.7 12 11.7C9.96 11.7 8.3 10.04 8.3 8ZM4.8 20C4.8 16.2 8 14.4 12 14.4C16 14.4 19.2 16.2 19.2 20", "") }
    val MoreVert: ImageVector by lazy { icon("MoreVert", "", "M10.5 5.2C10.5 4.37 11.17 3.7 12 3.7C12.83 3.7 13.5 4.37 13.5 5.2C13.5 6.03 12.83 6.7 12 6.7C11.17 6.7 10.5 6.03 10.5 5.2ZM10.5 12C10.5 11.17 11.17 10.5 12 10.5C12.83 10.5 13.5 11.17 13.5 12C13.5 12.83 12.83 13.5 12 13.5C11.17 13.5 10.5 12.83 10.5 12ZM10.5 18.8C10.5 17.97 11.17 17.3 12 17.3C12.83 17.3 13.5 17.97 13.5 18.8C13.5 19.63 12.83 20.3 12 20.3C11.17 20.3 10.5 19.63 10.5 18.8Z") }
    val MoreHoriz: ImageVector by lazy { icon("MoreHoriz", "", "M3.7 12C3.7 11.17 4.37 10.5 5.2 10.5C6.03 10.5 6.7 11.17 6.7 12C6.7 12.83 6.03 13.5 5.2 13.5C4.37 13.5 3.7 12.83 3.7 12ZM10.5 12C10.5 11.17 11.17 10.5 12 10.5C12.83 10.5 13.5 11.17 13.5 12C13.5 12.83 12.83 13.5 12 13.5C11.17 13.5 10.5 12.83 10.5 12ZM17.3 12C17.3 11.17 17.97 10.5 18.8 10.5C19.63 10.5 20.3 11.17 20.3 12C20.3 12.83 19.63 13.5 18.8 13.5C17.97 13.5 17.3 12.83 17.3 12Z") }
    val LibraryMusic: ImageVector by lazy { icon("LibraryMusic", "M9.8 3.3H17.8Q20.8 3.3 20.8 6.3V14.3Q20.8 17.3 17.8 17.3H9.8Q6.8 17.3 6.8 14.3V6.3Q6.8 3.3 9.8 3.3ZM3.4 7.5V17.6Q3.4 20.8 6.6 20.8H16.5M15.8 12.2V7L18 8", "M12.0 12.4C12.0 11.41 12.81 10.6 13.8 10.6C14.79 10.6 15.600000000000001 11.41 15.600000000000001 12.4C15.600000000000001 13.39 14.79 14.200000000000001 13.8 14.200000000000001C12.81 14.200000000000001 12.0 13.39 12.0 12.4Z") }
    val Edit: ImageVector by lazy { icon("Edit", "M4.5 19.5L5.6 15L15.4 5.2Q17 3.6 18.6 5.2L18.8 5.4Q20.4 7 18.8 8.6L9 18.4ZM13.6 7.2L16.8 10.4", "") }
    val EditBold: ImageVector by lazy { icon("Edit", "M4.5 19.5L5.6 15L15.4 5.2Q17 3.6 18.6 5.2L18.8 5.4Q20.4 7 18.8 8.6L9 18.4ZM13.6 7.2L16.8 10.4", "", 3.3f) }
    val Close: ImageVector by lazy { icon("Close", "M6.5 6.5L17.5 17.5M17.5 6.5L6.5 17.5", "") }
    val Add: ImageVector by lazy { icon("Add", "M12 5V19M5 12H19", "", 2.9f) }
    val Remove: ImageVector by lazy { icon("Remove", "M5 12H19", "", 2.9f) }
    val RemoveCircle: ImageVector by lazy { icon("RemoveCircle", "M3.3000000000000007 12C3.3000000000000007 7.19 7.19 3.3000000000000007 12 3.3000000000000007C16.81 3.3000000000000007 20.7 7.19 20.7 12C20.7 16.81 16.81 20.7 12 20.7C7.19 20.7 3.3000000000000007 16.81 3.3000000000000007 12ZM8 12H16", "") }
    val RemoveCircleOutline: ImageVector by lazy { icon("RemoveCircleOutline", "M3.3000000000000007 12C3.3000000000000007 7.19 7.19 3.3000000000000007 12 3.3000000000000007C16.81 3.3000000000000007 20.7 7.19 20.7 12C20.7 16.81 16.81 20.7 12 20.7C7.19 20.7 3.3000000000000007 16.81 3.3000000000000007 12ZM8 12H16", "") }
    val Check: ImageVector by lazy { icon("Check", "M4.5 12.5L9.5 17.5L19.5 7", "", 2.9f) }
    val CheckCircle: ImageVector by lazy { icon("CheckCircle", "M3.3000000000000007 12C3.3000000000000007 7.19 7.19 3.3000000000000007 12 3.3000000000000007C16.81 3.3000000000000007 20.7 7.19 20.7 12C20.7 16.81 16.81 20.7 12 20.7C7.19 20.7 3.3000000000000007 16.81 3.3000000000000007 12ZM7.8 12.3L10.8 15.3L16.3 9.5", "") }
    val RadioButtonUnchecked: ImageVector by lazy { icon("RadioButtonUnchecked", "M3.3000000000000007 12C3.3000000000000007 7.19 7.19 3.3000000000000007 12 3.3000000000000007C16.81 3.3000000000000007 20.7 7.19 20.7 12C20.7 16.81 16.81 20.7 12 20.7C7.19 20.7 3.3000000000000007 16.81 3.3000000000000007 12Z", "") }
    val Settings: ImageVector by lazy { icon("Settings", "M5.2 12C5.2 8.24 8.24 5.2 12 5.2C15.76 5.2 18.8 8.24 18.8 12C18.8 15.76 15.76 18.8 12 18.8C8.24 18.8 5.2 15.76 5.2 12ZM18.80 12.00L21.00 12.00M16.81 16.81L18.36 18.36M12.00 18.80L12.00 21.00M7.19 16.81L5.64 18.36M5.20 12.00L3.00 12.00M7.19 7.19L5.64 5.64M12.00 5.20L12.00 3.00M16.81 7.19L18.36 5.64M9.6 12C9.6 10.67 10.67 9.6 12 9.6C13.33 9.6 14.4 10.67 14.4 12C14.4 13.33 13.33 14.4 12 14.4C10.67 14.4 9.6 13.33 9.6 12Z", "", 2.4f) }
    val SettingsBold: ImageVector by lazy { icon("Settings", "M5.2 12C5.2 8.24 8.24 5.2 12 5.2C15.76 5.2 18.8 8.24 18.8 12C18.8 15.76 15.76 18.8 12 18.8C8.24 18.8 5.2 15.76 5.2 12ZM18.80 12.00L21.00 12.00M16.81 16.81L18.36 18.36M12.00 18.80L12.00 21.00M7.19 16.81L5.64 18.36M5.20 12.00L3.00 12.00M7.19 7.19L5.64 5.64M12.00 5.20L12.00 3.00M16.81 7.19L18.36 5.64M9.6 12C9.6 10.67 10.67 9.6 12 9.6C13.33 9.6 14.4 10.67 14.4 12C14.4 13.33 13.33 14.4 12 14.4C10.67 14.4 9.6 13.33 9.6 12Z", "", 2.4f, 3.3f) }
    val Search: ImageVector by lazy { icon("Search", "M4.3 10.5C4.3 7.08 7.08 4.3 10.5 4.3C13.92 4.3 16.7 7.08 16.7 10.5C16.7 13.92 13.92 16.7 10.5 16.7C7.08 16.7 4.3 13.92 4.3 10.5ZM15.2 15.2L20 20", "", 2.9f) }
    val Image: ImageVector by lazy { icon("Image", "M7.3 3.8H16.7Q20.2 3.8 20.2 7.3V16.7Q20.2 20.2 16.7 20.2H7.3Q3.8 20.2 3.8 16.7V7.3Q3.8 3.8 7.3 3.8ZM5 17L9.5 12.5L13 16L15.5 13.5L19.5 17.5", "M13.7 8.8C13.7 8.08 14.28 7.500000000000001 15 7.500000000000001C15.72 7.500000000000001 16.3 8.08 16.3 8.8C16.3 9.52 15.72 10.100000000000001 15 10.100000000000001C14.28 10.100000000000001 13.7 9.52 13.7 8.8Z") }
    val AddPhotoAlternate: ImageVector by lazy { icon("AddPhotoAlternate", "M13 4H7Q4 4 4 7V17Q4 20 7 20H17Q20 20 20 17V11M5 17L9.5 12.5L13 16L15.5 13.5L19.5 17.5M18 2.8V8.2M15.3 5.5H20.7", "") }
    val Videocam: ImageVector by lazy { icon("Videocam", "M6 6H12.5Q15.5 6 15.5 9V15Q15.5 18 12.5 18H6Q3 18 3 15V9Q3 6 6 6ZM15.5 10.8L20.8 7.5V16.5L15.5 13.2", "") }
    val Palette: ImageVector by lazy { icon("Palette", "M12 3.5C7 3.5 3.5 7.3 3.5 12C3.5 16.7 7.3 20.5 12 20.5C13.6 20.5 14.3 19.5 14 18.2C13.6 16.5 14.6 15.3 16.2 15.3H17.6C19.6 15.3 20.5 14 20.5 12C20.5 7.3 17 3.5 12 3.5Z", "M6.9 11C6.9 10.39 7.39 9.9 8 9.9C8.61 9.9 9.1 10.39 9.1 11C9.1 11.61 8.61 12.1 8 12.1C7.39 12.1 6.9 11.61 6.9 11ZM9.9 7.8C9.9 7.19 10.39 6.699999999999999 11 6.699999999999999C11.61 6.699999999999999 12.1 7.19 12.1 7.8C12.1 8.41 11.61 8.9 11 8.9C10.39 8.9 9.9 8.41 9.9 7.8ZM14.4 8.8C14.4 8.19 14.89 7.700000000000001 15.5 7.700000000000001C16.11 7.700000000000001 16.6 8.19 16.6 8.8C16.6 9.41 16.11 9.9 15.5 9.9C14.89 9.9 14.4 9.41 14.4 8.8Z") }
    val Home: ImageVector by lazy { icon("Home", "M3.8 11L12 4.2L20.2 11M6 10V17.5Q6 20 8.5 20H15.5Q18 20 18 17.5V10M10 20V14.8H14V20", "") }
    val Refresh: ImageVector by lazy { icon("Refresh", "M19 12C19 15.9 15.9 19 12 19C8.1 19 5 15.9 5 12C5 8.1 8.1 5 12 5C14.5 5 16.6 6.2 17.9 8.2M18.6 4V8.6H14", "") }
    val RefreshBold: ImageVector by lazy { icon("Refresh", "M19 12C19 15.9 15.9 19 12 19C8.1 19 5 15.9 5 12C5 8.1 8.1 5 12 5C14.5 5 16.6 6.2 17.9 8.2M18.6 4V8.6H14", "", 3.3f) }
    val RestartAlt: ImageVector by lazy { icon("RestartAlt", "M5 12C5 15.9 8.1 19 12 19C15.9 19 19 15.9 19 12C19 8.1 15.9 5 12 5C9.5 5 7.4 6.2 6.1 8.2M5.4 4V8.6H10", "") }
    val History: ImageVector by lazy { icon("History", "M5 12C5 15.9 8.1 19 12 19C15.9 19 19 15.9 19 12C19 8.1 15.9 5 12 5C9.5 5 7.4 6.2 6.1 8.2M5.4 4V8.6H10M12 8.8V12.2L14.6 13.8", "") }
    val Schedule: ImageVector by lazy { icon("Schedule", "M3.3000000000000007 12C3.3000000000000007 7.19 7.19 3.3000000000000007 12 3.3000000000000007C16.81 3.3000000000000007 20.7 7.19 20.7 12C20.7 16.81 16.81 20.7 12 20.7C7.19 20.7 3.3000000000000007 16.81 3.3000000000000007 12ZM12 7.3V12L15.2 14", "") }
    val DragHandle: ImageVector by lazy { icon("DragHandle", "M5 9H19M5 15H19", "", 2.9f) }
    val Delete: ImageVector by lazy { icon("Delete", "M4.5 7H19.5M9 7V5Q9 3.8 10.2 3.8H13.8Q15 3.8 15 5V7M6.3 7L7.2 18Q7.4 20.2 9.5 20.2H14.5Q16.6 20.2 16.8 18L17.7 7M10 11V16M14 11V16", "") }
    val TrendingUp: ImageVector by lazy { icon("TrendingUp", "M3.5 17L9.5 11L13.5 15L20 8.5M15 7.5H20.5V13", "") }
    val SortByAlpha: ImageVector by lazy { icon("SortByAlpha", "M3.5 18L7.5 6L11.5 18M5 14H10M14.5 6.5H20L14.5 17.5H20", "") }
    val ScreenRotation: ImageVector by lazy { icon("ScreenRotation", "M11 4L20 13Q21.2 14.2 20 15.4L15.4 20Q14.2 21.2 13 20L4 11Q2.8 9.8 4 8.6L8.6 4Q9.8 2.8 11 4ZM16.5 3.5Q20 4.5 20.8 8M7.5 20.5Q4 19.5 3.2 16", "", 2.2f) }
    val MusicNote: ImageVector by lazy { icon("MusicNote", "M10.5 17V5L18 7", "M5.4 17C5.4 15.67 6.47 14.6 7.8 14.6C9.13 14.6 10.2 15.67 10.2 17C10.2 18.33 9.13 19.4 7.8 19.4C6.47 19.4 5.4 18.33 5.4 17Z") }
    val LockOpen: ImageVector by lazy { icon("LockOpen", "M7.3 11H16.7Q19.2 11 19.2 13.5V18.0Q19.2 20.5 16.7 20.5H7.3Q4.8 20.5 4.8 18.0V13.5Q4.8 11 7.3 11ZM8 11V8C8 5.6 9.8 3.8 12 3.8C14 3.8 15.6 5 16 6.8", "") }
    val Info: ImageVector by lazy { icon("Info", "M3.3000000000000007 12C3.3000000000000007 7.19 7.19 3.3000000000000007 12 3.3000000000000007C16.81 3.3000000000000007 20.7 7.19 20.7 12C20.7 16.81 16.81 20.7 12 20.7C7.19 20.7 3.3000000000000007 16.81 3.3000000000000007 12ZM12 11V16.5", "M11.2 7.6C11.2 7.16 11.56 6.8 12 6.8C12.44 6.8 12.8 7.16 12.8 7.6C12.8 8.04 12.44 8.4 12 8.4C11.56 8.4 11.2 8.04 11.2 7.6Z") }
    val FileOpen: ImageVector by lazy { icon("FileOpen", "M13 3.5H7Q4.8 3.5 4.8 5.7V18.3Q4.8 20.5 7 20.5H17Q19.2 20.5 19.2 18.3V9.7ZM13 3.5V9.7H19.2M9 15H15M12 12V18", "") }
    val Fullscreen: ImageVector by lazy { icon("Fullscreen", "M4 8.5V6Q4 4 6 4H8.5M15.5 4H18Q20 4 20 6V8.5M20 15.5V18Q20 20 18 20H15.5M8.5 20H6Q4 20 4 18V15.5", "") }
    val CenterFocusStrong: ImageVector by lazy { icon("CenterFocusStrong", "M4 8.5V6Q4 4 6 4H8.5M15.5 4H18Q20 4 20 6V8.5M20 15.5V18Q20 20 18 20H15.5M8.5 20H6Q4 20 4 18V15.5", "M9.4 12C9.4 10.56 10.56 9.4 12 9.4C13.44 9.4 14.6 10.56 14.6 12C14.6 13.44 13.44 14.6 12 14.6C10.56 14.6 9.4 13.44 9.4 12Z") }
    val AutoAwesome: ImageVector by lazy { icon("AutoAwesome", "", "M10 4C11 9 12 10 17 11C12 12 11 13 10 18C9 13 8 12 3 11C8 10 9 9 10 4ZM18 14C18.4 16.2 18.8 16.6 21 17C18.8 17.4 18.4 17.8 18 20C17.6 17.8 17.2 17.4 15 17C17.2 16.6 17.6 16.2 18 14Z") }
    val Album: ImageVector by lazy { icon("Album", "M3.3000000000000007 12C3.3000000000000007 7.19 7.19 3.3000000000000007 12 3.3000000000000007C16.81 3.3000000000000007 20.7 7.19 20.7 12C20.7 16.81 16.81 20.7 12 20.7C7.19 20.7 3.3000000000000007 16.81 3.3000000000000007 12ZM9.4 12C9.4 10.56 10.56 9.4 12 9.4C13.44 9.4 14.6 10.56 14.6 12C14.6 13.44 13.44 14.6 12 14.6C10.56 14.6 9.4 13.44 9.4 12Z", "") }
}
