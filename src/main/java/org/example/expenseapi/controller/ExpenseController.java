package org.example.expenseapi.controller;

import jakarta.validation.Valid;
import org.example.expenseapi.dto.*;
import org.example.expenseapi.model.Category;
import org.example.expenseapi.model.Currency;
import org.example.expenseapi.model.Record;
import org.example.expenseapi.model.User;
import org.example.expenseapi.repository.CategoryRepository;
import org.example.expenseapi.repository.CurrencyRepository;
import org.example.expenseapi.repository.RecordRepository;
import org.example.expenseapi.repository.UserRepository;
import org.example.expenseapi.security.AuthUser;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Locale;

@RestController
public class ExpenseController {

    private final UserRepository userRepository;
    private final CategoryRepository categoryRepository;
    private final RecordRepository recordRepository;
    private final CurrencyRepository currencyRepository;

    public ExpenseController(
            UserRepository userRepository,
            CategoryRepository categoryRepository,
            RecordRepository recordRepository,
            CurrencyRepository currencyRepository
    ) {
        this.userRepository = userRepository;
        this.categoryRepository = categoryRepository;
        this.recordRepository = recordRepository;
        this.currencyRepository = currencyRepository;
    }


    @GetMapping("/currency")
    public List<CurrencyResponse> getCurrencies() {
        return currencyRepository.findAll().stream()
                .map(CurrencyResponse::from)
                .toList();
    }

    @PostMapping("/currency")
    public ResponseEntity<CurrencyResponse> createCurrency(@Valid @RequestBody CurrencyRequest body) {
        String normalizedCode = body.code().trim().toUpperCase(Locale.ROOT);
        if (currencyRepository.existsByCodeIgnoreCase(normalizedCode)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Currency with code '" + normalizedCode + "' already exists");
        }
        Currency saved = currencyRepository.save(new Currency(normalizedCode, body.rate()));
        return ResponseEntity.status(HttpStatus.CREATED).body(CurrencyResponse.from(saved));
    }

    @DeleteMapping("/currency/{currencyId}")
    public ResponseEntity<Void> deleteCurrency(@PathVariable Long currencyId) {
        if (!currencyRepository.existsById(currencyId)) {
            return ResponseEntity.notFound().build();
        }
        currencyRepository.deleteById(currencyId);
        return ResponseEntity.noContent().build();
    }


    @GetMapping("/users")
    public List<UserResponse> getUsers() {
        return userRepository.findAll().stream()
                .map(UserResponse::from)
                .toList();
    }

    @GetMapping("/user/{userId}")
    public ResponseEntity<UserResponse> getUser(
            @PathVariable Long userId,
            @AuthenticationPrincipal AuthUser auth
    ) {
        if (auth.isUser() && !userId.equals(auth.id())) {
            return ResponseEntity.notFound().build();
        }
        return userRepository.findById(userId)
                .map(u -> ResponseEntity.ok(UserResponse.from(u)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PatchMapping("/user/{userId}/role")
    public ResponseEntity<UserResponse> updateUserRole(
            @PathVariable Long userId,
            @Valid @RequestBody RoleUpdateRequest body
    ) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        user.setRole(body.role().toLowerCase(Locale.ROOT));
        User saved = userRepository.save(user);
        return ResponseEntity.ok(UserResponse.from(saved));
    }

    @DeleteMapping("/user/{userId}")
    public ResponseEntity<Void> deleteUser(@PathVariable Long userId) {
        if (!userRepository.existsById(userId)) {
            return ResponseEntity.notFound().build();
        }
        userRepository.deleteById(userId);
        return ResponseEntity.noContent().build();
    }


    @GetMapping("/category")
    public List<CategoryResponse> getCategories(@AuthenticationPrincipal AuthUser auth) {
        List<Category> list = auth.isUser()
                ? categoryRepository.findByUserIsNullOrUserId(auth.id())
                : categoryRepository.findAll();

        return list.stream().map(CategoryResponse::from).toList();
    }

    @PostMapping("/category/global")
    public ResponseEntity<CategoryResponse> createGlobalCategory(@Valid @RequestBody CategoryRequest body) {
        Category saved = categoryRepository.save(new Category(body.name().trim(), null));
        return ResponseEntity.status(HttpStatus.CREATED).body(CategoryResponse.from(saved));
    }

    @PostMapping("/category")
    public ResponseEntity<CategoryResponse> createPersonalCategory(
            @Valid @RequestBody CategoryRequest body,
            @AuthenticationPrincipal AuthUser auth
    ) {
        User owner = userRepository.findById(auth.id())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        Category saved = categoryRepository.save(new Category(body.name().trim(), owner));
        return ResponseEntity.status(HttpStatus.CREATED).body(CategoryResponse.from(saved));
    }

    @DeleteMapping("/category/{categoryId}")
    public ResponseEntity<Void> deleteCategory(
            @PathVariable Long categoryId,
            @AuthenticationPrincipal AuthUser auth
    ) {
        if (auth.isAuditor()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Auditor cannot delete categories");
        }

        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found"));

        if (auth.isUser()) {
            if (category.getUser() == null) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only admin can delete global categories");
            }
            if (!category.getUser().getId().equals(auth.id())) {
                return ResponseEntity.notFound().build();
            }
        }

        categoryRepository.delete(category);
        return ResponseEntity.noContent().build();
    }


    @PostMapping("/record")
    public ResponseEntity<RecordResponse> createRecord(
            @Valid @RequestBody RecordRequest body,
            @AuthenticationPrincipal AuthUser auth
    ) {
        Long targetUserId;
        if (auth.isUser()) {
            if (body.userId() != null && !body.userId().equals(auth.id())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Cannot create record for another user");
            }
            targetUserId = auth.id();
        } else {
            targetUserId = body.userId() != null ? body.userId() : auth.id();
        }

        User user = userRepository.findById(targetUserId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        Category category = categoryRepository.findById(body.categoryId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found"));

        if (category.getUser() != null && !category.getUser().getId().equals(user.getId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found");
        }

        Currency currency;
        if (body.currencyCode() != null && !body.currencyCode().isBlank()) {
            currency = currencyRepository.findByCodeIgnoreCase(body.currencyCode().trim())
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.NOT_FOUND,
                            "Currency '" + body.currencyCode().trim() + "' not found"
                    ));
        } else if (user.getDefaultCurrency() != null) {
            currency = user.getDefaultCurrency();
        } else {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Currency code is not provided and user has no default currency set"
            );
        }

        Instant timestamp = body.createdAt() != null ? body.createdAt() : Instant.now();
        Record saved = recordRepository.save(new Record(user, category, currency, timestamp, body.amount()));
        return ResponseEntity.status(HttpStatus.CREATED).body(RecordResponse.from(saved));
    }

    @GetMapping("/record/{recordId}")
    public ResponseEntity<RecordResponse> getRecord(
            @PathVariable Long recordId,
            @AuthenticationPrincipal AuthUser auth
    ) {
        Record record = recordRepository.findById(recordId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Record not found"));

        if (auth.isUser() && !record.getUser().getId().equals(auth.id())) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(RecordResponse.from(record));
    }

    @DeleteMapping("/record/{recordId}")
    public ResponseEntity<Void> deleteRecord(
            @PathVariable Long recordId,
            @AuthenticationPrincipal AuthUser auth
    ) {
        if (auth.isAuditor()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Auditor cannot delete records");
        }

        Record record = recordRepository.findById(recordId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Record not found"));

        if (auth.isUser() && !record.getUser().getId().equals(auth.id())) {
            return ResponseEntity.notFound().build();
        }

        recordRepository.delete(record);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/record")
    public List<RecordResponse> getRecords(
            @RequestParam(name = "user_id", required = false) Long userId,
            @RequestParam(name = "category_id", required = false) Long categoryId,
            @AuthenticationPrincipal AuthUser auth
    ) {
        if (userId == null && categoryId == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "At least one query parameter ('user_id' or 'category_id') is required for filtration"
            );
        }

        Long effectiveUserId = userId;
        if (auth.isUser()) {
            if (userId != null && !userId.equals(auth.id())) {
                return List.of();
            }
            effectiveUserId = auth.id();
        }

        List<Record> found;
        if (effectiveUserId != null && categoryId != null) {
            found = recordRepository.findByUserIdAndCategoryId(effectiveUserId, categoryId);
        } else if (effectiveUserId != null) {
            found = recordRepository.findByUserId(effectiveUserId);
        } else {
            found = recordRepository.findByCategoryId(categoryId);
        }

        return found.stream().map(RecordResponse::from).toList();
    }
}