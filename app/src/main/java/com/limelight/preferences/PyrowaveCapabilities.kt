/* SPDX-License-Identifier: GPL-3.0-only */
package com.limelight.preferences

import android.os.Bundle
import androidx.core.os.BundleCompat
import com.limelight.nvstream.jni.MoonBridge

internal enum class PyrowaveProbeFailure {
    LOADER_UNAVAILABLE, NO_DEVICES, QUERY_FAILED,
}

internal class PyrowaveCapabilities(private val raw: Bundle) {
    val loaderVersion = raw.getInt("loaderVersion")
    val androidSurface = raw.getBoolean("androidSurface")
    val swapchainColorspace = raw.getBoolean("swapchainColorspace")
    val vkResult = raw.getInt("vkResult").takeIf { raw.containsKey("vkResult") }
    val devices = BundleCompat.getParcelableArray(raw, "devices", Bundle::class.java).orEmpty()
        .filterIsInstance<Bundle>()
        .map(::PyrowaveGpuCapabilities)
    val failure = when (raw.getString("error")) {
        null -> null
        "loader_unavailable" -> PyrowaveProbeFailure.LOADER_UNAVAILABLE
        "no_devices" -> PyrowaveProbeFailure.NO_DEVICES
        else -> PyrowaveProbeFailure.QUERY_FAILED
    }

    fun supportsStaging(device: PyrowaveGpuCapabilities): Boolean =
        loaderVersion >= VULKAN_1_2 && device.apiVersion >= VULKAN_1_2 &&
            device.graphicsComputeQueue && device.hasSubgroupOperations &&
            device.hasSubgroupSizeRange && device.hasStoragePath

    fun supportsSurface(device: PyrowaveGpuCapabilities): Boolean =
        supportsStaging(device) && androidSurface && loaderVersion >= VULKAN_1_3 &&
            device.apiVersion >= VULKAN_1_3 && device.swapchain

    companion object {
        fun read(): PyrowaveCapabilities? = try {
            MoonBridge.queryPyrowaveCapabilities()?.let(::PyrowaveCapabilities)
        } catch (_: LinkageError) {
            null
        } catch (_: RuntimeException) {
            null
        }
    }
}

internal class PyrowaveGpuCapabilities(device: Bundle) {
    val name = device.getString("name").orEmpty()
    val apiVersion = device.getInt("apiVersion")
    val subgroupSize = device.getInt("subgroupSize")
    val subgroupOperations = device.getInt("subgroupOperations")
    val subgroupSizeControl = device.getBoolean("subgroupSizeControl")
    val computeFullSubgroups = device.getBoolean("computeFullSubgroups")
    val maxComputeWorkGroupInvocations = device.getInt("maxComputeWorkGroupInvocations")
    val maxComputeSharedMemorySize = device.getInt("maxComputeSharedMemorySize")
    val minSubgroupSize = device.getInt("minSubgroupSize")
    val maxSubgroupSize = device.getInt("maxSubgroupSize")
    val storageBuffer8BitAccess = device.getBoolean("storageBuffer8BitAccess")
    val maxTexelBufferElements = device.getInt("maxTexelBufferElements").toLong() and 0xffffffffL
    val graphicsComputeQueue = device.getBoolean("graphicsComputeQueue")
    val swapchain = device.getBoolean("swapchain")
    val hdrMetadata = device.getBoolean("hdrMetadata")
    val nativeVivid = device.getBoolean("nativeVivid")
    val hasSubgroupOperations =
        subgroupOperations and REQUIRED_SUBGROUP_OPERATIONS == REQUIRED_SUBGROUP_OPERATIONS &&
            device.getInt("subgroupStages") and COMPUTE_STAGE != 0
    val hasSubgroupSizeRange = subgroupRangeSupportsDecoder(device)
    val hasStoragePath = storageBuffer8BitAccess || maxTexelBufferElements >= MIN_TEXEL_BUFFER_ELEMENTS

    private fun subgroupRangeSupportsDecoder(device: Bundle): Boolean {
        if (!subgroupSizeControl || !computeFullSubgroups ||
            minSubgroupSize <= 0 || maxSubgroupSize < minSubgroupSize
        ) return false
        if (minSubgroupSize >= 4 && maxSubgroupSize <= 128) return true
        if (maxSubgroupSize < 4 || minSubgroupSize > 128) return false
        return device.getInt("requiredSubgroupSizeStages") and COMPUTE_STAGE != 0
    }
}

private const val VULKAN_1_2 = (1 shl 22) or (2 shl 12)
private const val VULKAN_1_3 = (1 shl 22) or (3 shl 12)
private const val COMPUTE_STAGE = 0x20
private const val REQUIRED_SUBGROUP_OPERATIONS = 0x3f
private const val MIN_TEXEL_BUFFER_ELEMENTS = 16L * 1024 * 1024

internal fun vulkanVersionString(version: Int): String =
    listOf((version ushr 22) and 0x7f, (version ushr 12) and 0x3ff, version and 0xfff).joinToString(".")
