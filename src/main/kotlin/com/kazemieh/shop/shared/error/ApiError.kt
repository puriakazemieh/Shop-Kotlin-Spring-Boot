package com.kazemieh.shop.shared.error

import org.springframework.http.HttpStatus
import java.time.OffsetDateTime

data class ApiError(
    val message: String? = "Something API related went wrong",
    val status: Int = HttpStatus.BAD_REQUEST.value(),
    val code: Int = status,
    val errorCode: String? = null,
    val path: String? = null,
    val timestamp: OffsetDateTime = OffsetDateTime.now()
)
