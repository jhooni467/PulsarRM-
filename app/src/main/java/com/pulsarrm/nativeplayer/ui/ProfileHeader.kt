package com.pulsarrm.nativeplayer.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsarrm.nativeplayer.PlaylistStore
import com.pulsarrm.nativeplayer.tr
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Nombre, foto y portada propios; todo local (files/profile) e incluido en la copia de seguridad. */
private object ProfileStore {
    private const val PREFS = "pulsar_profile"
    fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun file(context: Context, name: String): File = File(File(context.filesDir, "profile"), name)

    /** Copia reducida de la imagen elegida; devuelve el nombre del archivo o null. */
    fun saveImage(context: Context, bitmap: Bitmap, prefix: String): String? = runCatching {
        val name = "${prefix}_${System.currentTimeMillis()}.jpg"
        val target = file(context, name)
        target.parentFile?.mkdirs()
        target.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it)) }
        name
    }.getOrNull()
}

@Composable
private fun rememberProfileImage(name: String?): Bitmap? {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(null, name) {
        value = name?.let { withContext(Dispatchers.IO) { BitmapFactory.decodeFile(ProfileStore.file(context, it).path) } }
    }
    return bitmap
}

/** Cabecera de Inicio: portada con degradado, foto grande, nombre y la marca discreta en una esquina. */
@Composable
fun ProfileHeader(songCount: Int, onOpenSettings: () -> Unit, onRefresh: () -> Unit) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val prefs = remember { ProfileStore.prefs(context) }
    var name by remember { mutableStateOf(prefs.getString("name", "").orEmpty()) }
    var avatar by remember { mutableStateOf(prefs.getString("avatar", null)) }
    var banner by remember { mutableStateOf(prefs.getString("banner", null)) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    var pending by remember { mutableStateOf<Pair<String, Bitmap>?>(null) }
    val bannerAspect = (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp - 28) / 206f
    fun pick(key: String, uri: Uri?) {
        if (uri == null) return
        scope.launch {
            val bitmap = withContext(Dispatchers.IO) { PlaylistStore.decode(context, uri) }
            failed = bitmap == null
            if (bitmap != null) pending = key to bitmap
        }
    }
    fun replace(key: String, image: Bitmap) {
        scope.launch {
            val saved = withContext(Dispatchers.IO) { ProfileStore.saveImage(context, image, key) }
            failed = saved == null
            if (saved != null) {
                val old = prefs.getString(key, null)
                prefs.edit().putString(key, saved).apply()
                old?.let { ProfileStore.file(context, it).delete() }
                if (key == "avatar") avatar = saved else banner = saved
            }
        }
    }
    fun remove(key: String) {
        prefs.getString(key, null)?.let { ProfileStore.file(context, it).delete() }
        prefs.edit().remove(key).apply()
        if (key == "avatar") avatar = null else banner = null
    }
    val pickAvatar = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { pick("avatar", it) }
    val pickBanner = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { pick("banner", it) }
    val images = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)

    val bannerImage = rememberProfileImage(banner)
    val avatarImage = rememberProfileImage(avatar)

    // Altura fija y contenida: «Selecciones para ti» queda a la vista justo debajo.
    Box(Modifier.fillMaxWidth().height(206.dp).clip(RoundedCornerShape(30.dp))) {
        if (bannerImage != null) Image(bannerImage.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(scheme.primary.copy(alpha = 0.85f), scheme.primary.copy(alpha = 0.35f), scheme.surface))))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.42f), 0.35f to Color.Transparent, 1f to scheme.background.copy(alpha = 0.96f))))

        Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            // Marca discreta y de un solo color.
            PulsarStar(Modifier.size(14.dp), color = Color.White.copy(alpha = 0.9f))
            Text("PulsarRM+", Modifier.weight(1f).padding(start = 6.dp), color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            val round = Modifier.padding(start = 8.dp).size(48.dp)
            IconButton(onClick = onRefresh, modifier = round) { Icon(PulsarIcons.RefreshBold, tr("Actualizar biblioteca"), Modifier.size(21.dp), tint = Color.White) }
            IconButton(onClick = { editing = true }, modifier = round) { Icon(PulsarIcons.EditBold, tr("Editar perfil"), Modifier.size(21.dp), tint = Color.White) }
            IconButton(onClick = onOpenSettings, modifier = round) { Icon(PulsarIcons.SettingsBold, tr("Ajustes"), Modifier.size(21.dp), tint = Color.White) }
        }

        Column(Modifier.align(Alignment.BottomStart).padding(start = 18.dp, end = 18.dp, bottom = 12.dp)) {
            Box(
                Modifier.size(82.dp).clip(CircleShape).background(scheme.surface).border(3.dp, scheme.background, CircleShape)
                    .clickable { editing = true },
                contentAlignment = Alignment.Center
            ) {
                if (avatarImage != null) Image(avatarImage.asImageBitmap(), tr("Foto de perfil"), Modifier.fillMaxSize().padding(3.dp).clip(CircleShape), contentScale = ContentScale.Crop)
                else Icon(PulsarIcons.Person, tr("Foto de perfil"), Modifier.size(40.dp), tint = scheme.onSurfaceVariant)
            }
            Text(name.ifBlank { tr("Tu nombre") }, color = scheme.onBackground, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row {
                Text(tr("{0} canciones en tu biblioteca", songCount), Modifier.weight(1f), color = scheme.onSurfaceVariant, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }

    pending?.let { (key, bitmap) ->
        val round = key == "avatar"
        ImageEditor(bitmap, round, if (round) 1f else bannerAspect, { pending = null }) { pending = null; replace(key, it) }
    }

    if (editing) {
        var draft by rememberSaveable { mutableStateOf(name) }
        fun saveName() {
            name = draft.trim().take(40)
            prefs.edit().putString("name", name).apply()
        }
        PulsarDialog(
            onDismissRequest = { editing = false },
            title = { Text(tr("Editar perfil")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(draft, { draft = it.take(40) }, Modifier.fillMaxWidth(), label = { Text(tr("Tu nombre")) }, singleLine = true, shape = RoundedCornerShape(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PulsarTextButton(onClick = { pickAvatar.launch(images) }) { Text(tr("Cambiar foto")) }
                        PulsarTextButton(onClick = { remove("avatar") }, enabled = avatar != null) { Text(tr("Quitar")) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PulsarTextButton(onClick = { pickBanner.launch(images) }) { Text(tr("Cambiar fondo")) }
                        PulsarTextButton(onClick = { remove("banner") }, enabled = banner != null) { Text(tr("Quitar")) }
                    }
                    if (failed) Text(tr("No se pudo abrir esa imagen. Elige otra."), color = scheme.error)
                }
            },
            confirmButton = { PulsarButton(onClick = { saveName(); editing = false }) { Text(tr("Guardar")) } },
            dismissButton = { PulsarTextButton(onClick = { editing = false }) { Text(tr("Cancelar")) } }
        )
    }
}
