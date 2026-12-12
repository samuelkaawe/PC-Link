package com.locallink.app.network

import android.content.Context
import com.locallink.app.model.DiscoveryResponse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketException
import java.net.UnknownHostException

/**
 * Beacon de descoberta LAN (UDP porta 50505).
 *
 * Envia um datagrama {"type":"discover"} para o endereco de broadcast e escuta
 * respostas unicast do servidor Windows. Cada resposta eh convertida em
 * [DiscoveryResponse] e entregue via callback.
 */
object LanDiscovery {

    private const val PORT = 50505
    private const val BROADCAST_ADDRESS = "255.255.255.255"
    private const val RECEIVE_TIMEOUT_MS = 3000

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Inicia a descoberta UDP.
     *
     * @param scope escopo de corotina usado para executar a operacao de rede.
     * @param onDiscovered invocado para cada servidor descoberto na rede local.
     * @return [Job] que pode ser cancelado para parar a descoberta.
     * @throws IOException se nao for possivel abrir o socket UDP.
     */
    fun discover(
        scope: CoroutineScope,
        onDiscovered: (DiscoveryResponse) -> Unit
    ): Job {
        return scope.launch(Dispatchers.IO) {
            var socket: DatagramSocket? = null
            try {
                socket = DatagramSocket(PORT)
                socket.broadcast = true
                socket.soTimeout = RECEIVE_TIMEOUT_MS

                val discoverMsg = """{"type":"discover"}""".toByteArray()
                val broadcastAddr = InetAddress.getByName(BROADCAST_ADDRESS)
                val sendPacket = DatagramPacket(
                    discoverMsg,
                    discoverMsg.size,
                    broadcastAddr,
                    PORT
                )
                socket.send(sendPacket)

                val buffer = ByteArray(4096)
                while (true) {
                    val receivePacket = DatagramPacket(buffer, buffer.size)
                    socket.receive(receivePacket)

                    val raw = String(
                        receivePacket.data,
                        0,
                        receivePacket.length,
                        java.nio.charset.StandardCharsets.UTF_8
                    ).trim()

                    val response: DiscoveryResponse = try {
                        json.decodeFromString(DiscoveryResponse.serializer(), raw)
                    } catch (e: Exception) {
                        // Ignora datagramas que nao correspondam ao esquema esperado.
                        continue
                    }

                    // Entrega no escopo do chamador (main thread seguro via callback).
                    onDiscovered(response)
                }
            } catch (e: SocketException) {
                // Socket fechado / cancelado: fim esperado da descoberta.
            } catch (e: UnknownHostException) {
                throw IOException("Endereco de broadcast invalido: $BROADCAST_ADDRESS", e)
            } finally {
                socket?.close()
            }
        }
    }
}
