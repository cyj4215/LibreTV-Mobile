package com.cyj4215.libretvmobile.data.api

sealed interface ApiResult<out T> {
    data class Success<T>(val value: T) : ApiResult<T>
    data class HttpFailure(val code: Int, val message: String) : ApiResult<Nothing>
    data class NetworkFailure(val message: String) : ApiResult<Nothing>
    data class ParseFailure(val message: String) : ApiResult<Nothing>
}

class LibreTvParseException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)
