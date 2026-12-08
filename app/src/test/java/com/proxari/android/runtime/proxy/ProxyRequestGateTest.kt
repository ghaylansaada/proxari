package com.proxari.android.runtime.proxy

import com.proxari.android.runtime.connectivity.CellularConnectivityState
import com.proxari.android.runtime.rotation.IpRotationState
import com.proxari.android.runtime.tunnel.TunnelState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProxyRequestGateTest {

    @Test
    fun `isOpen true when connected idle and tunnel not required`() {
        val gate = ProxyRequestGate(
            cellularConnectivity = FakeCellular(CellularConnectivityState.Connected),
            ipRotation = FakeRotation(IpRotationState.Idle),
            tunnel = FakeTunnel(TunnelState.Disconnected),
        )

        assertTrue(gate.isOpen(requireTunnel = false))
    }

    @Test
    fun `isOpen false when tunnel required but disconnected`() {
        val gate = ProxyRequestGate(
            cellularConnectivity = FakeCellular(CellularConnectivityState.Connected),
            ipRotation = FakeRotation(IpRotationState.Idle),
            tunnel = FakeTunnel(TunnelState.Disconnected),
        )

        assertFalse(gate.isOpen(requireTunnel = true))
    }

    @Test
    fun `isOpen false while rotation in progress`() {
        val gate = ProxyRequestGate(
            cellularConnectivity = FakeCellular(CellularConnectivityState.Connected),
            ipRotation = FakeRotation(
                IpRotationState.InProgress(attempt = 1, maxAttempts = 3, status = "working"),
            ),
            tunnel = FakeTunnel(TunnelState.Connected(remoteHost = "vps", remotePort = 1)),
        )

        assertFalse(gate.isOpen(requireTunnel = true))
    }

    @Test
    fun `isOpen false without cellular`() {
        val gate = ProxyRequestGate(
            cellularConnectivity = FakeCellular(CellularConnectivityState.Disconnected),
            ipRotation = FakeRotation(IpRotationState.Idle),
            tunnel = FakeTunnel(TunnelState.Connected(remoteHost = "vps", remotePort = 1)),
        )

        assertFalse(gate.isOpen(requireTunnel = true))
    }

    @Test
    fun `awaitOpen returns false on timeout while rotating`() = runTest {
        val gate = ProxyRequestGate(
            cellularConnectivity = FakeCellular(CellularConnectivityState.Connected),
            ipRotation = FakeRotation(
                IpRotationState.InProgress(attempt = 1, maxAttempts = 3, status = "working"),
            ),
            tunnel = FakeTunnel(TunnelState.Connected(remoteHost = "vps", remotePort = 1)),
        )

        val result = async { gate.awaitOpen(requireTunnel = true, timeoutMs = 1_000) }
        advanceTimeBy(1_000)
        runCurrent()

        assertFalse(result.await())
    }

    @Test
    fun `awaitOpen becomes true after rotation finishes`() = runTest {
        val rotation = FakeRotation(
            IpRotationState.InProgress(attempt = 1, maxAttempts = 3, status = "working"),
        )
        val gate = ProxyRequestGate(
            cellularConnectivity = FakeCellular(CellularConnectivityState.Connected),
            ipRotation = rotation,
            tunnel = FakeTunnel(TunnelState.Connected(remoteHost = "vps", remotePort = 1)),
        )

        val result = async { gate.awaitOpen(requireTunnel = true, timeoutMs = 5_000) }
        advanceTimeBy(500)
        runCurrent()
        rotation.state = IpRotationState.Idle
        advanceTimeBy(500)
        runCurrent()

        assertTrue(result.await())
    }

    @Test
    fun `awaitOpen waits for cellular then succeeds`() = runTest {
        val cellular = FakeCellular(CellularConnectivityState.Disconnected)
        val gate = ProxyRequestGate(
            cellularConnectivity = cellular,
            ipRotation = FakeRotation(IpRotationState.Idle),
            tunnel = FakeTunnel(TunnelState.Connected(remoteHost = "vps", remotePort = 1)),
        )

        val result = async { gate.awaitOpen(requireTunnel = true, timeoutMs = 5_000) }
        runCurrent()
        cellular.connect()
        runCurrent()

        assertTrue(result.await())
    }

    private class FakeCellular(
        initial: CellularConnectivityState,
    ) : CellularConnectivitySource {
        private val flow = MutableStateFlow(initial)
        override val state: CellularConnectivityState get() = flow.value

        fun connect() {
            flow.value = CellularConnectivityState.Connected
        }

        override suspend fun awaitConnected(timeoutMs: Long): Boolean {
            if (state is CellularConnectivityState.Connected) return true
            flow.first { it is CellularConnectivityState.Connected }
            return true
        }
    }

    private class FakeRotation(
        initial: IpRotationState,
    ) : IpRotationStateSource {
        override var state: IpRotationState = initial
    }

    private class FakeTunnel(
        initial: TunnelState,
    ) : TunnelStateSource {
        override val state: StateFlow<TunnelState> = MutableStateFlow(initial)
    }
}
