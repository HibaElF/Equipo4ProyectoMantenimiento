package es.uclm.esibuy.backend.services;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import es.uclm.esibuy.backend.dto.RegistroAdministradorRequest;
import es.uclm.esibuy.backend.exceptions.InvalidRegistrationException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;

// Errores por campo del alta de administrador, con el mismo formato que el alta de cliente y de vendedor.
final class ValidacionAltaAdministrador {

	private ValidacionAltaAdministrador() {
	}

	static void comprobar(Validator validator, RegistroAdministradorRequest request) {
		Map<String, List<String>> errores = new LinkedHashMap<>();
		for (ConstraintViolation<RegistroAdministradorRequest> incumplimiento : validator.validate(request)) {
			errores.computeIfAbsent(incumplimiento.getPropertyPath().toString(), campo -> new ArrayList<>())
					.add(incumplimiento.getMessage());
		}
		if (!errores.isEmpty()) {
			throw new InvalidRegistrationException(errores);
		}
	}
}
