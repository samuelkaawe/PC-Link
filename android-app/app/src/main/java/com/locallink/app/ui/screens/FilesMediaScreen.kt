package com.locallink.app.ui.screens

import android.content.Context
import android.net.Uri
import androidx.activity.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.GetContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.locallink.app.network.LanClient
import com.locallink.app.model.FileItem
import com.locallink.app.model.ServerInfo
import com.locallink.app.ui.theme.LanLinkTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Tela de gerenciamento de arquivos e midia entre PC e Android.
 *
 * Navega pelas pastas compartilhadas do servidor, baixa arquivos para o
 * Android e envia arquivos locais do Android para a pasta compartilhada do PC.
 *
 * @param lanClient cliente de rede ja conectado ao servidor.
 * @param server informacoes do servidor conectado.
 * @param onBack acionado quando o usuario pressiona voltar.
 */
@Composable
fun FilesMediaScreen(
    lanClient: LanClient,
    server: ServerInfo,
    onBack: () -> Unit
) {
    val context = LocalActivity.current ?: error("Activity nao disponivel")
    val scope = rememberCoroutineScope()

    var currentPath by remember { mutableStateOf("") }
    var pathStack by remember { mutableStateOf<List<String>>(emptyList()) }
    var files by remember { mutableStateOf<List<FileItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    val pickLauncher = rememberLauncherForActivityResult(
        contract = GetContent()
    ) { uri: Uri? ->
        uri?.let { selectedUri ->
            scope.launch {
                try {
                    val tempFile = copyUriToFile(context, selectedUri, "upload_${System.currentTimeMillis()}.dat")
                    uploadFile(tempFile)
                } catch (e: Exception) {
                    message = "Erro ao selecionar arquivo: ${e.message ?: e.toString()}"
                }
            }
        }
    }

    fun loadFiles() {
        scope.launch {
            isLoading = true
            try {
                val result = lanClient.httpListFiles(server)
                files = result
                message = ""
            } catch (e: Exception) {
                message = "Erro ao listar arquivos: ${e.message ?: e.toString()}"
            } finally {
                isLoading = false
            }
        }
    }

    fun navigateToFolder(folderName: String) {
        val newPath = if (currentPath.isEmpty()) folderName else "$currentPath/$folderName"
        pathStack = pathStack + currentPath
        currentPath = newPath
        loadFiles()
    }

    fun goUp() {
        if (pathStack.isNotEmpty()) {
            currentPath = pathStack.last()
            pathStack = pathStack.dropLast(1)
            loadFiles()
        }
    }

    fun downloadFile(item: FileItem) {
        scope.launch {
            isLoading = true
            try {
                val response = lanClient.httpDownloadFile(server, item.path)
                response.body?.bytes()?.let { bytes ->
                    val outFile = File(context.cacheDir, item.name)
                    outFile.writeBytes(bytes)
                    message = "Baixado: ${outFile.absolutePath}"
                } ?: run {
                    message = "Falha ao baixar: corpo vazio"
                }
            } catch (e: Exception) {
                message = "Erro ao baixar: ${e.message ?: e.toString()}"
            } finally {
                isLoading = false
            }
        }
    }

    fun uploadFile(file: File) {
        scope.launch {
            isLoading = true
            val targetPath = if (currentPath.isEmpty()) file.name else "$currentPath/${file.name}"
            try {
                val response = lanClient.httpUploadFile(server, targetPath, file)
                if (response.isSuccessful) {
                    message = "Enviado: ${file.name}"
                    loadFiles()
                } else {
                    message = "Falha no upload: HTTP ${response.code}"
                }
            } catch (e: Exception) {
                message = "Erro ao enviar: ${e.message ?: e.toString()}"
            } finally {
                isLoading = false
            }
        }
    }

    fun copyUriToFile(context: Context, uri: Uri, fileName: String): File {
        val outputFile = File(context.cacheDir, fileName)
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(outputFile).use { output ->
                input.copyTo(output)
            }
        } ?: throw IllegalStateException("Nao foi possivel abrir o URI selecionado")
        return outputFile
    }

    fun iconFor(item: FileItem): ImageVector {
        return if (item.is_dir) {
            Icons.Default.Folder
        } else {
            val name = item.name.lowercase()
            when {
                name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".png") ||
                name.endsWith(".gif") || name.endsWith(".webp") -> Icons.Default.Image
                name.endsWith(".mp4") || name.endsWith(".avi") || name.endsWith(".mkv") ||
                name.endsWith(".mov") || name.endsWith(".webm") -> Icons.Default.VideoLabel
                else -> Icons.Default.InsertDriveFile
            }
        }
    }

    LaunchedEffect(Unit) {
        loadFiles()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Arquivos e Midia") },
            navigationIcon = {
                IconButton(onClick = { onBack() }) {
                    Icon(
                        imageVector = Icons.Default.ArrowBack,
                        contentDescription = "Voltar"
                    )
                }
            },
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (pathStack.isNotEmpty()) {
                IconButton(onClick = { goUp() }) {
                    Icon(
                        imageVector = Icons.Default.ArrowUpward,
                        contentDescription = "Subir pasta"
                    )
                }
            }
            Text(
                text = if (currentPath.isEmpty()) "raiz (shared)" else currentPath,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
        }

        Divider()

        if (message.isNotEmpty()) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        LazyColumn(
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
        ) {
            items(
                items = files,
                key = { it.path }
            ) { item ->
                Card(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    shape = RoundedShape(8.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                            .clickable {
                                if (item.is_dir) {
                                    navigateToFolder(item.name)
                                } else {
                                    downloadFile(item)
                                }
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = iconFor(item),
                            contentDescription = item.name,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp)
                        )
                        Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1
                            )
                            Text(
                                text = if (item.is_dir) "Pasta" else "${item.size} bytes",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!item.is_dir) {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = "Baixar ${item.name}",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        if (isLoading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.End
        ) {
            FloatingActionButton(
                onClick = { pickLauncher.launch("*/*") },
                containerColor = MaterialTheme.colorScheme.primary
            ) {
                Icon(
                    imageVector = Icons.Default.Upload,
                    contentDescription = "Enviar arquivo para o PC"
                )
            }
        }
    }
}
