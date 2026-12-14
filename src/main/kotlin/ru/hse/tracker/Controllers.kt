package ru.hse.tracker

import jakarta.servlet.http.HttpServletRequest
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.web.bind.annotation.*
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException

class NotFoundException(message: String) : RuntimeException(message)

private fun Task.requireValid() {
    require(title.isNotBlank()) { "title must not be blank" }
    require(priority in PRIORITIES) { "priority must be one of $PRIORITIES" }
}

@RestController
class HealthController(
    private val jdbc: JdbcClient,
    private val info: AppInfo,
) {
    @GetMapping("/health")
    fun health() = mapOf("status" to "ok", "version" to info.version)

    @GetMapping("/ready")
    fun ready(): ResponseEntity<Map<String, String>> {
        return try {
            jdbc.sql("SELECT 1").query(Int::class.java).single()
            ResponseEntity.ok(mapOf("status" to "ready", "version" to info.version))
        } catch (_: Exception) {
            ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(mapOf("status" to "not_ready", "version" to info.version))
        }
    }
}

@RestController
@RequestMapping("/api/v1/tags")
class TagController(private val repo: TagRepository) {

    @GetMapping
    fun list() = repo.findAll()

    @GetMapping("/{id}")
    fun get(@PathVariable id: Long) = repo.findById(id) ?: throw NotFoundException("tag $id not found")

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun create(@RequestBody body: Tag): Tag {
        require(body.name.isNotBlank()) { "name must not be blank" }
        return repo.create(body.copy(name = body.name.trim()))
    }

    @PutMapping("/{id}")
    fun update(@PathVariable id: Long, @RequestBody body: Tag): Tag {
        require(body.name.isNotBlank()) { "name must not be blank" }
        return repo.update(id, body.copy(name = body.name.trim()))
            ?: throw NotFoundException("tag $id not found")
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun delete(@PathVariable id: Long) {
        if (!repo.delete(id)) throw NotFoundException("tag $id not found")
    }
}

@RestController
@RequestMapping("/api/v1/tasks")
class TaskController(
    private val repo: TaskRepository,
    private val metrics: AppMetrics,
) {

    @GetMapping
    fun list(@RequestParam(required = false) tagId: Long?) = repo.findAll(tagId)

    @GetMapping("/{id}")
    fun get(@PathVariable id: Long) = repo.findById(id) ?: throw NotFoundException("task $id not found")

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun create(@RequestBody body: Task): Task {
        body.requireValid()
        val created = metrics.recordSave { repo.create(body) }
        metrics.taskCreated()
        if (created.done) metrics.recordCompletion(created.createdAt!!)
        return created
    }

    @PutMapping("/{id}")
    fun update(@PathVariable id: Long, @RequestBody body: Task): Task {
        body.requireValid()
        val before = repo.findById(id) ?: throw NotFoundException("task $id not found")
        val saved = metrics.recordSave {
            repo.update(id, body) ?: throw NotFoundException("task $id not found")
        }
        if (!before.done && saved.done) metrics.recordCompletion(before.createdAt!!)
        return saved
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun delete(@PathVariable id: Long) {
        if (repo.findById(id) == null) throw NotFoundException("task $id not found")
        if (!repo.delete(id)) throw NotFoundException("task $id not found")
    }
}

@RestControllerAdvice
class ErrorHandler {
    @ExceptionHandler
    @ResponseStatus(HttpStatus.NOT_FOUND)
    fun notFound(e: NotFoundException, request: HttpServletRequest): ErrorResponse {
        val message = e.message ?: "not found"
        logRequest(request, HttpStatus.NOT_FOUND.value(), message)
        return ErrorResponse(message)
    }

    @ExceptionHandler
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    fun badRequest(e: IllegalArgumentException, request: HttpServletRequest): ErrorResponse {
        val message = e.message ?: "bad request"
        logRequest(request, HttpStatus.BAD_REQUEST.value(), message)
        return ErrorResponse(message)
    }

    @ExceptionHandler
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    fun badParam(e: MethodArgumentTypeMismatchException, request: HttpServletRequest): ErrorResponse {
        val message = "${e.name} must be an integer"
        logRequest(request, HttpStatus.BAD_REQUEST.value(), message)
        return ErrorResponse(message)
    }

    @ExceptionHandler
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    fun badBody(e: HttpMessageNotReadableException, request: HttpServletRequest): ErrorResponse {
        val message = "invalid request body"
        logRequest(request, HttpStatus.BAD_REQUEST.value(), message)
        return ErrorResponse(message)
    }

    @ExceptionHandler
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    fun constraint(e: DataIntegrityViolationException, request: HttpServletRequest): ErrorResponse {
        val message = "constraint violation"
        logRequest(request, HttpStatus.BAD_REQUEST.value(), message)
        return ErrorResponse(message)
    }

    @ExceptionHandler
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    fun unexpected(e: Exception, request: HttpServletRequest): ErrorResponse {
        logRequest(request, HttpStatus.INTERNAL_SERVER_ERROR.value(), e.message ?: "internal error", e)
        return ErrorResponse("internal error")
    }
}
