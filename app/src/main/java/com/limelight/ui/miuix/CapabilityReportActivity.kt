package com.limelight.ui.miuix

import com.limelight.ui.expressive.GroupItem

import com.limelight.ui.expressive.LocalExpressive
import com.limelight.ui.components.AppSection
import com.limelight.ui.expressive.ExpressiveRow
import com.limelight.ui.expressive.ExpressiveTopBarAction
import com.limelight.ui.components.AppCard
import com.limelight.ui.components.AppPage

import android.content.ClipData
import android.content.ClipboardManager
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecInfo.CodecCapabilities
import android.media.MediaCodecInfo.CodecProfileLevel
import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.Build
import android.os.Bundle
import android.view.Display
import com.limelight.utils.LocalizedActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.limelight.R
import com.limelight.preferences.PyrowaveCapabilities
import com.limelight.preferences.PyrowaveProbeFailure
import com.limelight.preferences.vulkanVersionString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Copy

class CapabilityReportActivity : LocalizedActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        showPage(onBackWithoutPreview = ::finish, previewPreviousPage = true) {
            val title = stringResource(R.string.miuix_capability_report)
            var report by remember { mutableStateOf<List<CapabilitySection>?>(null) }
            LaunchedEffect(Unit) {
                val displaySections = deviceAndDisplaySections()
                report = withContext(Dispatchers.IO) {
                    displaySections + decoderSections() + pyrowaveSections()
                }
            }
            AppPage(
                title = title,
                onBack = ::finish,
                scrollHaptics = true,
                actions = {
                    report?.let { sections ->
                        val label = stringResource(R.string.miuix_cap_copy)
                        val copyReport: () -> Unit = {
                            val text = sections.joinToString("\n\n") { section ->
                                listOf(section.title).plus(section.rows.map { (label, value) -> "$label  $value" })
                                    .joinToString("\n")
                            }
                            getSystemService(ClipboardManager::class.java)
                                ?.setPrimaryClip(ClipData.newPlainText(title, text))
                        }
                        if (LocalExpressive.current) ExpressiveTopBarAction(R.drawable.ms_content_copy, label, copyReport)
                        else TopBarIconButton(MiuixIcons.Symbol.Copy, label, copyReport)
                    }
                },
            ) { insets ->
                LazyColumn(
                    modifier = Modifier.fillMaxSize().consumeWindowInsets(insets),
                    contentPadding = pagePadding(insets),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val sections = report
                    if (sections == null) {
                        item {
                            if (LocalExpressive.current) androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth())
                            else AppCard { BasicComponent(title = stringResource(R.string.miuix_cap_loading)) }
                        }
                    } else {
                        items(sections) { section ->
                            AppSection(section.title) {
                                section.rows.forEachIndexed { index, (label, value) ->
                                    if (LocalExpressive.current) GroupItem(index, section.rows.size) {
                                        ExpressiveRow(label, value)
                                    }
                                    else BasicComponent(title = label, summary = value)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun deviceAndDisplaySections(): List<CapabilitySection> = buildList {
        val unknown = getString(R.string.miuix_cap_unknown)
        val device = listOf(
            row(R.string.miuix_cap_brand, Build.BRAND),
            row(R.string.miuix_cap_model, Build.MODEL),
            row(R.string.miuix_cap_platform, Build.HARDWARE),
            row(R.string.miuix_cap_soc, listOf(Build.SOC_MANUFACTURER, Build.SOC_MODEL).joinToString(" ")),
            row(R.string.miuix_cap_android, getString(R.string.miuix_cap_android_value, Build.VERSION.RELEASE, Build.VERSION.SDK_INT)),
            row(R.string.miuix_cap_abi, Build.SUPPORTED_ABIS.joinToString(", ")),
        )
        add(section(R.string.miuix_cap_device, device))

        val targetDisplay = display
        if (targetDisplay == null) {
            add(section(R.string.miuix_cap_display, listOf(row(R.string.miuix_cap_display, unknown))))
            return@buildList
        }

        val mode = targetDisplay.mode
        val displayModes = targetDisplay.supportedModes
            .sortedWith(compareByDescending<Display.Mode> { it.physicalWidth.toLong() * it.physicalHeight }
                .thenByDescending { it.refreshRate })
            .map { getString(R.string.miuix_cap_display_mode, it.physicalWidth, it.physicalHeight, it.refreshRate) }
            .distinct()
        add(section(R.string.miuix_cap_display, listOf(
            row(R.string.miuix_cap_display_mode_label, getString(
                R.string.miuix_cap_display_mode, mode.physicalWidth, mode.physicalHeight, targetDisplay.refreshRate,
            )),
            row(R.string.miuix_cap_density, getString(R.string.miuix_cap_dpi, resources.displayMetrics.densityDpi)),
            row(R.string.miuix_cap_modes, displayModes.joinToString("\n").ifBlank { unknown }),
            row(R.string.miuix_cap_wide_gamut, status(targetDisplay.isWideColorGamut)),
        )))

        val hdr = targetDisplay.hdrCapabilities
        val formats = listOf(
            Display.HdrCapabilities.HDR_TYPE_HDR10 to "HDR10",
            Display.HdrCapabilities.HDR_TYPE_HDR10_PLUS to "HDR10+",
            Display.HdrCapabilities.HDR_TYPE_HLG to "HLG",
            Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION to "Dolby Vision",
        )
        add(CapabilitySection("HDR", buildList {
            add(row(R.string.miuix_cap_display_hdr, hdr?.let { status(targetDisplay.isHdr) } ?: unknown))
            formats.forEach { (id, name) ->
                add(CapabilityRow(name, hdr?.let { status(id in it.supportedHdrTypes) } ?: unknown))
            }

            if (hdr != null && hdr.supportedHdrTypes.isNotEmpty()) {
                add(row(R.string.miuix_cap_hdr_peak, hdrLuminance(hdr.desiredMaxLuminance)))
                add(row(R.string.miuix_cap_hdr_max_average, hdrLuminance(hdr.desiredMaxAverageLuminance)))
                add(row(R.string.miuix_cap_hdr_min, hdrLuminance(hdr.desiredMinLuminance)))
            }
            if (Build.VERSION.SDK_INT >= 34) {
                val ratio = targetDisplay.hdrSdrRatio.takeIf {
                    targetDisplay.isHdrSdrRatioAvailable && it.isFinite() && it >= 1f
                }
                add(row(R.string.miuix_cap_hdr_ratio, ratio?.let {
                    getString(R.string.miuix_cap_ratio, it)
                } ?: unknown))
            }
            if (Build.VERSION.SDK_INT >= 36) {
                val highestRatio = targetDisplay.highestHdrSdrRatio
                if (highestRatio.isFinite() && highestRatio > 1f) {
                    add(row(R.string.miuix_cap_hdr_peak_ratio, getString(R.string.miuix_cap_ratio, highestRatio)))
                }
            }
        }))
    }

    private fun hdrLuminance(value: Float): String =
        if (value.isFinite() && value >= 0f) getString(R.string.miuix_cap_nits, value)
        else getString(R.string.miuix_cap_unknown)

    private fun decoderSections(): List<CapabilitySection> {
        val codecs = runCatching { MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos }
            .getOrElse {
                return listOf(section(R.string.miuix_cap_decoders, listOf(
                    row(R.string.miuix_cap_decoders, getString(R.string.miuix_cap_query_failed)),
                )))
            }
        val formats = listOf(
            "H.264" to MediaFormat.MIMETYPE_VIDEO_AVC,
            "HEVC" to MediaFormat.MIMETYPE_VIDEO_HEVC,
            "AV1" to MediaFormat.MIMETYPE_VIDEO_AV1,
        )
        return formats.map { (name, mime) ->
            val matching = codecs.filter { !it.isEncoder && !it.isAlias && it.supportedTypes.any { type -> type.equals(mime, ignoreCase = true) } }
                .sortedByDescending { it.isHardwareAccelerated }
            CapabilitySection(
                getString(R.string.miuix_cap_decoder_title, name),
                matching.map { codec -> CapabilityRow(codec.name, decoderDetails(codec, mime)) }
                    .ifEmpty { listOf(CapabilityRow(name, getString(R.string.miuix_cap_unsupported))) },
            )
        }
    }

    private fun decoderDetails(codec: MediaCodecInfo, mime: String): String = buildList {
        add(getString(when {
            codec.isHardwareAccelerated -> R.string.miuix_cap_hardware
            codec.isSoftwareOnly -> R.string.miuix_cap_software
            else -> R.string.miuix_cap_unknown
        }))
        val caps = runCatching { codec.getCapabilitiesForType(mime) }.getOrNull()
        if (caps == null) {
            add(getString(R.string.miuix_cap_query_failed))
            return@buildList
        }

        val profiles = caps.profileLevels.map { it.profile }.distinct()
        if (profiles.isNotEmpty()) {
            val knownNames = decoderProfileNames(mime)
            add(getString(R.string.miuix_cap_profiles, profiles.joinToString(", ") { profile ->
                knownNames[profile] ?: "0x" + profile.toUInt().toString(16)
            }))
        }
        val main10 = when (mime) {
            MediaFormat.MIMETYPE_VIDEO_HEVC -> CodecProfileLevel.HEVCProfileMain10
            MediaFormat.MIMETYPE_VIDEO_AV1 -> CodecProfileLevel.AV1ProfileMain10
            else -> null
        }
        val hdr10 = when (mime) {
            MediaFormat.MIMETYPE_VIDEO_HEVC -> CodecProfileLevel.HEVCProfileMain10HDR10
            MediaFormat.MIMETYPE_VIDEO_AV1 -> CodecProfileLevel.AV1ProfileMain10HDR10
            else -> null
        }
        val hdr10Plus = when (mime) {
            MediaFormat.MIMETYPE_VIDEO_HEVC -> CodecProfileLevel.HEVCProfileMain10HDR10Plus
            MediaFormat.MIMETYPE_VIDEO_AV1 -> CodecProfileLevel.AV1ProfileMain10HDR10Plus
            else -> null
        }
        val tenBit = listOfNotNull(main10, hdr10, hdr10Plus).any { it in profiles }
        if (main10 != null) {
            add(getString(R.string.miuix_cap_10bit, status(tenBit)))
            add(getString(R.string.miuix_cap_hdr10_profile, status(hdr10 in profiles || hdr10Plus in profiles)))
            add(getString(R.string.miuix_cap_hdr10_plus_profile, status(hdr10Plus in profiles)))
            add(getString(R.string.miuix_cap_p010, status(CodecCapabilities.COLOR_FormatYUVP010 in caps.colorFormats)))
        }

        val secureOnly = caps.isFeatureRequired(CodecCapabilities.FEATURE_SecurePlayback)
        val tunneledOnly = caps.isFeatureRequired(CodecCapabilities.FEATURE_TunneledPlayback)
        if (secureOnly) add(getString(R.string.miuix_cap_secure_only))
        if (tunneledOnly) add(getString(R.string.miuix_cap_tunneled_only))
        add(getString(R.string.miuix_cap_low_latency, status(caps.isFeatureSupported(CodecCapabilities.FEATURE_LowLatency))))
        add(getString(R.string.miuix_cap_adaptive_playback, status(caps.isFeatureSupported(CodecCapabilities.FEATURE_AdaptivePlayback))))

        val video = caps.videoCapabilities
        if (video != null) {
            val widths = video.supportedWidths
            val heights = video.supportedHeights
            add(getString(R.string.miuix_cap_width_range, widths.lower, widths.upper))
            add(getString(R.string.miuix_cap_height_range, heights.lower, heights.upper))
            add(getString(R.string.miuix_cap_4k, status(video.isSizeSupported(3840, 2160))))

            val sizes = listOf(1280 to 720, 1920 to 1080, 2560 to 1440, 3840 to 2160)
            val rates = listOf(30, 60, 90, 120)
            val modes = sizes.mapNotNull { (width, height) ->
                val supported = rates.filter { video.areSizeAndRateSupported(width, height, it.toDouble()) }
                supported.takeIf { it.isNotEmpty() }?.let {
                    getString(R.string.miuix_cap_size_rates, width, height, it.joinToString(", "))
                }
            }
            if (modes.isNotEmpty()) {
                add(getString(R.string.miuix_cap_declared_modes))
                addAll(modes)
            }

            // Match the reference report's HEVC probe at 1080p. This configures a codec without a surface.
            if (mime == MediaFormat.MIMETYPE_VIDEO_HEVC && tenBit && codec.isHardwareAccelerated &&
                !secureOnly && !tunneledOnly && video.isSizeSupported(1920, 1080)
            ) {
                add(getString(R.string.miuix_cap_hlg_transfer, probeTransfer(codec.name, mime, MediaFormat.COLOR_TRANSFER_HLG)))
                add(getString(R.string.miuix_cap_pq_transfer, probeTransfer(codec.name, mime, MediaFormat.COLOR_TRANSFER_ST2084)))
            }
        }
    }.joinToString("\n")

    private fun probeTransfer(codecName: String, mime: String, transfer: Int): String {
        val accepted = try {
            val codec = MediaCodec.createByCodecName(codecName)
            try {
                val format = MediaFormat.createVideoFormat(mime, 1920, 1080).apply {
                    setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT2020)
                    setInteger(MediaFormat.KEY_COLOR_TRANSFER, transfer)
                    setInteger(MediaFormat.KEY_COLOR_TRANSFER_REQUEST, transfer)
                }
                codec.configure(format, null, null, 0)
                codec.inputFormat.getInteger(MediaFormat.KEY_COLOR_TRANSFER_REQUEST, 0) == transfer
            } finally {
                codec.release()
            }
        } catch (_: Exception) {
            return getString(R.string.miuix_cap_transfer_unavailable)
        }
        return getString(if (accepted) R.string.miuix_cap_transfer_accepted else R.string.miuix_cap_transfer_unaccepted)
    }

    private fun decoderProfileNames(mime: String): Map<Int, String> = when (mime) {
        MediaFormat.MIMETYPE_VIDEO_AVC -> mapOf(
            CodecProfileLevel.AVCProfileBaseline to "Baseline",
            CodecProfileLevel.AVCProfileConstrainedBaseline to "Constrained Baseline",
            CodecProfileLevel.AVCProfileMain to "Main",
            CodecProfileLevel.AVCProfileExtended to "Extended",
            CodecProfileLevel.AVCProfileHigh to "High",
            CodecProfileLevel.AVCProfileConstrainedHigh to "Constrained High",
            CodecProfileLevel.AVCProfileHigh10 to "High 10",
            CodecProfileLevel.AVCProfileHigh422 to "High 4:2:2",
            CodecProfileLevel.AVCProfileHigh444 to "High 4:4:4",
        )
        MediaFormat.MIMETYPE_VIDEO_HEVC -> mapOf(
            CodecProfileLevel.HEVCProfileMain to "Main",
            CodecProfileLevel.HEVCProfileMain10 to "Main 10",
            CodecProfileLevel.HEVCProfileMainStill to "Main Still Picture",
            CodecProfileLevel.HEVCProfileMain10HDR10 to "Main 10 HDR10",
            CodecProfileLevel.HEVCProfileMain10HDR10Plus to "Main 10 HDR10+",
        )
        MediaFormat.MIMETYPE_VIDEO_AV1 -> mapOf(
            CodecProfileLevel.AV1ProfileMain8 to "Main 8",
            CodecProfileLevel.AV1ProfileMain10 to "Main 10",
            CodecProfileLevel.AV1ProfileMain10HDR10 to "Main 10 HDR10",
            CodecProfileLevel.AV1ProfileMain10HDR10Plus to "Main 10 HDR10+",
        )
        else -> emptyMap()
    }

    private fun pyrowaveSections(): List<CapabilitySection> = buildList {
        val probe = PyrowaveCapabilities.read()
        add(CapabilitySection("Pyrowave", buildList {
            add(row(R.string.miuix_cap_pyrowave_runtime, getString(R.string.miuix_cap_pyrowave_unbundled)))
            if (probe == null || probe.failure != null) {
                val error = when (probe?.failure) {
                    PyrowaveProbeFailure.LOADER_UNAVAILABLE -> R.string.miuix_cap_vulkan_unavailable
                    PyrowaveProbeFailure.NO_DEVICES -> R.string.miuix_cap_vulkan_no_gpu
                    else -> R.string.miuix_cap_query_failed
                }
                add(row(R.string.miuix_cap_vulkan_loader, getString(error)))
                probe?.vkResult?.let { add(CapabilityRow("VkResult", it.toString())) }
            }
            if (probe != null && probe.loaderVersion != 0) {
                add(row(R.string.miuix_cap_vulkan_version, vulkanVersionString(probe.loaderVersion)))
                add(CapabilityRow("VK_KHR_android_surface", status(probe.androidSurface)))
                add(CapabilityRow("VK_EXT_swapchain_colorspace", status(probe.swapchainColorspace)))
            }
        }))

        probe?.devices?.forEach { gpu ->
            add(CapabilitySection(gpu.name.ifBlank { "Vulkan GPU" }, buildList {
                add(CapabilityRow("Vulkan", vulkanVersionString(gpu.apiVersion)))
                add(row(R.string.miuix_cap_pyrowave_staging, status(probe.supportsStaging(gpu))))
                add(row(R.string.miuix_cap_pyrowave_surface, status(probe.supportsSurface(gpu))))
                add(row(R.string.miuix_cap_compute_queue, status(gpu.graphicsComputeQueue)))
                add(row(R.string.miuix_cap_subgroup_operations, status(gpu.hasSubgroupOperations)))
                add(row(R.string.miuix_cap_subgroup_flags, "0x" + gpu.subgroupOperations.toUInt().toString(16)))
                add(CapabilityRow("subgroupSizeControl", status(gpu.subgroupSizeControl)))
                add(CapabilityRow("computeFullSubgroups", status(gpu.computeFullSubgroups)))
                add(row(R.string.miuix_cap_subgroup_size, gpu.subgroupSize.takeIf { it > 0 }?.toString()
                    ?: getString(R.string.miuix_cap_unknown)))
                add(row(R.string.miuix_cap_subgroup_range, if (gpu.minSubgroupSize > 0) {
                    getString(R.string.miuix_cap_range, gpu.minSubgroupSize, gpu.maxSubgroupSize, status(gpu.hasSubgroupSizeRange))
                } else {
                    status(false)
                }))
                add(row(R.string.miuix_cap_storage_path, status(gpu.hasStoragePath)))
                add(row(R.string.miuix_cap_8bit_storage, status(gpu.storageBuffer8BitAccess)))
                add(row(R.string.miuix_cap_max_workgroup, gpu.maxComputeWorkGroupInvocations.toString()))
                add(row(R.string.miuix_cap_shared_memory, getString(R.string.miuix_cap_kib,
                    gpu.maxComputeSharedMemorySize / 1024.0)))
                add(row(R.string.miuix_cap_texel_buffer, gpu.maxTexelBufferElements.toString()))
                add(CapabilityRow("VK_KHR_swapchain", status(gpu.swapchain)))
                add(CapabilityRow("VK_EXT_hdr_metadata", status(gpu.hdrMetadata)))
                add(CapabilityRow("VK_HUAWEI_hdr_vivid", status(gpu.nativeVivid)))
            }))
        }
    }

    private fun row(label: Int, value: String) = CapabilityRow(getString(label), value)

    private fun section(title: Int, rows: List<CapabilityRow>) = CapabilitySection(getString(title), rows)

    private fun status(supported: Boolean) =
        getString(if (supported) R.string.miuix_cap_supported else R.string.miuix_cap_unsupported)
}

private data class CapabilitySection(val title: String, val rows: List<CapabilityRow>)
private data class CapabilityRow(val label: String, val value: String)
