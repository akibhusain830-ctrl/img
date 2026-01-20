package com.image2pdf.core

import com.itextpdf.text.pdf.PdfReader
import com.itextpdf.text.pdf.PdfStamper
import com.itextpdf.text.pdf.PdfWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Utility for encrypting PDF files with password protection.
 * Uses iTextG library for encryption.
 */
object PdfEncryption {

    /**
     * Result of encryption operation.
     */
    sealed class EncryptionResult {
        data class Success(val file: File) : EncryptionResult()
        data class Error(val message: String) : EncryptionResult()
    }

    /**
     * Encrypts a PDF file with a password.
     * 
     * @param inputFile The PDF file to encrypt
     * @param outputFile The output encrypted PDF file
     * @param userPassword Password required to open the PDF
     * @param ownerPassword Password for full access (defaults to userPassword if not specified)
     * @return EncryptionResult indicating success or failure
     */
    suspend fun encryptPdf(
        inputFile: File,
        outputFile: File,
        userPassword: String,
        ownerPassword: String = userPassword
    ): EncryptionResult = withContext(Dispatchers.IO) {
        try {
            if (!inputFile.exists()) {
                return@withContext EncryptionResult.Error("Input file not found")
            }

            if (userPassword.isEmpty()) {
                return@withContext EncryptionResult.Error("Password cannot be empty")
            }

            // Read the original PDF
            val reader = PdfReader(inputFile.absolutePath)
            
            // Create encrypted output
            val outputStream = FileOutputStream(outputFile)
            val stamper = PdfStamper(reader, outputStream)
            
            // Set encryption with AES 128-bit
            stamper.setEncryption(
                userPassword.toByteArray(),
                ownerPassword.toByteArray(),
                PdfWriter.ALLOW_PRINTING or PdfWriter.ALLOW_COPY,
                PdfWriter.ENCRYPTION_AES_128
            )
            
            stamper.close()
            reader.close()
            outputStream.close()
            
            EncryptionResult.Success(outputFile)
        } catch (e: Exception) {
            e.printStackTrace()
            EncryptionResult.Error(e.message ?: "Encryption failed")
        }
    }

    /**
     * Encrypts a PDF in place (replaces the original file).
     */
    suspend fun encryptPdfInPlace(
        pdfFile: File,
        password: String
    ): EncryptionResult = withContext(Dispatchers.IO) {
        try {
            // Create temp file for encrypted output
            val tempFile = File(pdfFile.parent, "temp_encrypted_${System.currentTimeMillis()}.pdf")
            
            val result = encryptPdf(pdfFile, tempFile, password)
            
            when (result) {
                is EncryptionResult.Success -> {
                    // Replace original with encrypted version
                    pdfFile.delete()
                    tempFile.renameTo(pdfFile)
                    EncryptionResult.Success(pdfFile)
                }
                is EncryptionResult.Error -> {
                    tempFile.delete()
                    result
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            EncryptionResult.Error(e.message ?: "Encryption failed")
        }
    }
}
