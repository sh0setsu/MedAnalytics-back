package com.medanalytics.dto;

import java.util.List;

public record ImportResult(int imported, int failed, List<String> errors) { }