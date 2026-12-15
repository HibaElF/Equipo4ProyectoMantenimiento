package es.uclm.esibuy.backend.controllers;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

import es.uclm.esibuy.backend.dto.ApiErrorResponse;

// Agrupa por campo los errores de validación de una petición.
final class ErroresDeCampos {

	private ErroresDeCampos() {
	}

	static ApiErrorResponse respuesta(MethodArgumentNotValidException exception) {
		Map<String, List<String>> errors = new LinkedHashMap<>();
		for (FieldError fieldError : exception.getBindingResult().getFieldErrors()) {
			errors.computeIfAbsent(fieldError.getField(), field -> new ArrayList<>())
					.add(fieldError.getDefaultMessage());
		}
		return new ApiErrorResponse("Revisa los campos del formulario.", errors);
	}
}
