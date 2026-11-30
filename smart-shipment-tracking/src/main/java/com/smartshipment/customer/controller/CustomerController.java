package com.smartshipment.customer.controller;

import java.net.URI;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.smartshipment.customer.dto.CustomerRequest;
import com.smartshipment.customer.dto.CustomerResponse;
import com.smartshipment.customer.service.CustomerService;

import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@RestController
@RequestMapping("/api/customers")
@Tag(name = "Customers", description = "Sender contact records. These are business records, not login accounts.")
public class CustomerController {
	private final CustomerService customerService;

	public CustomerController(CustomerService customerService) {
		this.customerService = customerService;
	}

	@GetMapping
	@Operation(summary = "List customers")
	public List<CustomerResponse> findAll() {
		return customerService.findAll();
	}

	@GetMapping("/{id}")
	@Operation(summary = "Get a customer")
	public CustomerResponse findById(@PathVariable Long id) {
		return customerService.findById(id);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Create a customer", description = "Email addresses must be unique.")
	public ResponseEntity<CustomerResponse> create(@Valid @RequestBody CustomerRequest request) {
		CustomerResponse created = customerService.create(request);
		return ResponseEntity.created(URI.create("/api/customers/" + created.id())).body(created);
	}

	@PutMapping("/{id}")
	@Operation(summary = "Update customer contact details")
	public CustomerResponse update(@PathVariable Long id, @Valid @RequestBody CustomerRequest request) {
		return customerService.update(id, request);
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Delete a customer", description = "Deletes the customer. Linked shipments block deletion with 409.")
	public ResponseEntity<Void> delete(@PathVariable Long id) {
		customerService.delete(id);
		return ResponseEntity.noContent().build();
	}
}
