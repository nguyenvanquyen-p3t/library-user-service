package com.library.userservice.wallet.dto;

import java.time.Instant;
import java.util.List;

public record WalletTransactionPage(List<Item> items, int page, int size, long totalElements) {
    public WalletTransactionPage {
        items = List.copyOf(items);
    }

    public record Item(long id, String type, String availableDelta, String heldDelta, Instant createdAt) {}
}
