package ru.itmo.soa.worker;

import jakarta.ejb.Remote;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.inject.Inject;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;
import ru.itmo.soa.common.ApiException;
import ru.itmo.soa.common.Models.*;
import ru.itmo.soa.common.Settings;
import ru.itmo.soa.common.Validation;
import ru.itmo.soa.common.WorkerOperations;

@Stateless
@Remote(WorkerOperations.class)
// The repository manages the JDBC transactions for each operation.
@TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
public class WorkerBean implements WorkerOperations {
    @Inject WorkerRepository repository;

    @Override public WorkerPage list(Map<String, List<String>> query) {
        return repository.list(query);
    }

    @Override public Worker create(WorkerInput input) {
        return repository.create(input);
    }

    @Override public Worker get(String id) {
        return repository.get(Validation.workerId(id));
    }

    @Override public Worker update(String id, WorkerInput input) {
        return repository.update(Validation.workerId(id), input);
    }

    @Override public void delete(String id) {
        repository.delete(Validation.workerId(id));
    }

    @Override public SalarySum sum() {
        return repository.sum();
    }

    @Override public WorkerCount count(String value) {
        return repository.count(WorkerQuery.positiveFloat(value));
    }

    @Override public SalaryList unique() {
        return repository.unique();
    }

    @Override public Worker move(String token, String worker, String from, String to) {
        authorize(token);
        return repository.move(Validation.workerId(worker), Validation.positiveLong(from, "id-from"),
            Validation.positiveLong(to, "id-to"));
    }

    @Override public IndexResult index(String token, String organization, String coefficient) {
        authorize(token);
        return repository.index(Validation.positiveLong(organization, "org-id"),
            Validation.coefficient(coefficient));
    }

    private void authorize(String token) {
        String expected = Settings.get("INTERNAL_TOKEN", "");
        if (expected.isBlank() || token == null || !MessageDigest.isEqual(
            expected.getBytes(StandardCharsets.UTF_8), token.getBytes(StandardCharsets.UTF_8))) {
            throw new ApiException(403, "INTERNAL_ACCESS_DENIED", "Служебная операция доступна только HR-сервису");
        }
    }
}
