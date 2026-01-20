package com.image2pdf.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.image2pdf.app.R
import com.image2pdf.utils.PreferencesManager

/**
 * Purchase screen for removing watermark and ads.
 * Connected to BillingManager for real Google Play purchases.
 */
@Composable
fun PurchaseScreen(
    onComplete: () -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? android.app.Activity
    val prefs = remember { PreferencesManager(context) }
    val billingManager = remember { (context.applicationContext as com.image2pdf.app.PixScanApplication).billingManager }
    
    var isPurchasing by remember { mutableStateOf(false) }
    var productDetails by remember { mutableStateOf<com.android.billingclient.api.ProductDetails?>(null) }
    var priceText by remember { mutableStateOf("$4.99") }
    
    val purchaseState by billingManager.purchaseState.collectAsState()
    val connectionState by billingManager.connectionState.collectAsState()
    
    // Connect to billing and load product details
    LaunchedEffect(Unit) {
        billingManager.connect()
    }
    
    // Load product details when connected
    LaunchedEffect(connectionState) {
        if (connectionState is com.image2pdf.billing.ConnectionState.Connected) {
            val details = billingManager.queryProductDetails()
            productDetails = details
            details?.let {
                priceText = it.oneTimePurchaseOfferDetails?.formattedPrice ?: "$4.99"
            }
        }
    }
    
    // Handle purchase completion
    LaunchedEffect(purchaseState) {
        when (purchaseState) {
            is com.image2pdf.billing.PurchaseState.Purchased -> {
                prefs.isPremium = true
                onComplete()
            }
            is com.image2pdf.billing.PurchaseState.Pending -> {
                isPurchasing = false
                Toast.makeText(
                    context, 
                    context.getString(R.string.purchase_pending_msg), 
                    Toast.LENGTH_LONG
                ).show()
            }
            is com.image2pdf.billing.PurchaseState.Cancelled -> {
                isPurchasing = false
            }
            is com.image2pdf.billing.PurchaseState.Error -> {
                isPurchasing = false
                Toast.makeText(context, context.getString(R.string.settings_version_title), Toast.LENGTH_SHORT).show() // Using generic version title for error instead
            }
            else -> {}
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Close button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                IconButton(onClick = onCancel) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cancel))
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Icon
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Star,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Title
            Text(
                text = stringResource(R.string.purchase_title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(32.dp))

            // Benefits
            BenefitItem(
                icon = Icons.Default.Block,
                text = stringResource(R.string.purchase_benefit_no_ads)
            )
            Spacer(modifier = Modifier.height(12.dp))
            BenefitItem(
                icon = Icons.Default.CheckCircle,
                text = stringResource(R.string.purchase_benefit_no_watermark)
            )

            Spacer(modifier = Modifier.weight(1f))

            // Price
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.purchase_one_time),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(R.string.purchase_no_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = priceText,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Buy button
            Button(
                onClick = {
                    isPurchasing = true
                    val details = productDetails
                    if (activity != null && details != null) {
                        billingManager.launchPurchaseFlow(activity, details)
                    } else {
                        Toast.makeText(
                            context,
                            context.getString(R.string.purchase_not_available),
                            Toast.LENGTH_SHORT
                        ).show()
                        isPurchasing = false
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                ),
                enabled = connectionState is com.image2pdf.billing.ConnectionState.Connected && !isPurchasing
            ) {
                if (isPurchasing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(
                        stringResource(R.string.purchase_upgrade, priceText),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Restore Purchase Button
            TextButton(
                onClick = {
                    billingManager.restorePurchases()
                    Toast.makeText(context, context.getString(R.string.purchase_checking), Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = connectionState is com.image2pdf.billing.ConnectionState.Connected
            ) {
                Text(
                    stringResource(R.string.purchase_restore),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    textDecoration = TextDecoration.Underline
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Cancel button
            TextButton(onClick = onCancel) {
                Text(stringResource(R.string.purchase_cancel))
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun BenefitItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f))
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium
        )
    }
}
