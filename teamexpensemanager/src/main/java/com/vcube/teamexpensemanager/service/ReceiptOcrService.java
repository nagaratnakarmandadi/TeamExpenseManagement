package com.vcube.teamexpensemanager.service;

import org.springframework.web.multipart.MultipartFile;

import com.vcube.teamexpensemanager.dto.ReceiptOcrResultDTO;

public interface ReceiptOcrService {

    ReceiptOcrResultDTO parseReceipt(MultipartFile file);
}
