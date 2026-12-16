package com.dsg.nexusmod.updates;

public record DownloadProgress(long bytesRead, long totalBytes, double percent) {
}
