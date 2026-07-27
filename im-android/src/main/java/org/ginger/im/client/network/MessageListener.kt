package org.ginger.im.client.network

import org.ginger.im.client.model.ImProtocolFrame

/**
 * Kotlin 版本的网络与解包监听器
 *
 * @author ginger
 */
interface MessageListener {
    fun onConnected(userId: String)
    fun onDisconnected(reason: String)
    fun onMessageReceived(frame: ImProtocolFrame, payloadText: String)
    fun onError(throwable: Throwable)
}
