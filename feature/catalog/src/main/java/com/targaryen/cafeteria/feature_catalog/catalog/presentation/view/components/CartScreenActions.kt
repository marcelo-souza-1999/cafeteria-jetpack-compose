package com.targaryen.cafeteria.feature_catalog.catalog.presentation.view.components

import com.targaryen.cafeteria.feature_catalog.catalog.presentation.model.ProductUiModel

data class CartScreenActions(
    val onIncreaseQuantity: (ProductUiModel) -> Unit,
    val onDecreaseQuantity: (ProductUiModel) -> Unit,
    val onRemoveProduct: (ProductUiModel) -> Unit,
    val onProductClick: (ProductUiModel) -> Unit,
    val onCheckoutClick: () -> Unit,
)
