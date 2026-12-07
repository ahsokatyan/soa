package ru.itmo.soa.worker;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.ejb.Schedule;
import jakarta.ejb.Singleton;
import jakarta.ejb.Startup;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.inject.Inject;
import java.io.IOException;
import java.net.URI;
import java.util.logging.Level;
import java.util.logging.Logger;
import ru.itmo.soa.common.ApiException;
import ru.itmo.soa.common.ConsulClient;
import ru.itmo.soa.common.Settings;

@Singleton
@Startup
@TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
public class WorkerRegistration {
    private static final Logger LOG = Logger.getLogger(WorkerRegistration.class.getName());
    @Inject WorkerRepository repository;
    private ConsulClient consul;
    private URI address;
    private String service;
    private String id;

    @PostConstruct
    void start() {
        String agent = Settings.get("CONSUL_URL", "");
        if (agent.isBlank()) {
            return;
        }
        consul = new ConsulClient(agent);
        address = URI.create(Settings.get("WORKER_URL", "https://localhost:8443/workers/api"));
        if (!"https".equals(address.getScheme()) || address.getHost() == null || address.getPort() < 1
            || address.getPath().isBlank() || address.getPath().endsWith("/")) {
            throw new IllegalArgumentException("SOA_WORKER_URL must be an HTTPS address with an explicit port and API path");
        }
        service = Settings.get("WORKER_SERVICE_NAME", "worker-service");
        id = Settings.get("WORKER_SERVICE_ID", service + "-" + address.getPort());
        try {
            consul.register(service, id, address);
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Cannot register Worker with Consul; will retry", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Schedule(second = "*/5", minute = "*", hour = "*", persistent = false)
    void heartbeat() {
        if (consul == null) {
            return;
        }
        boolean ready = true;
        try {
            repository.checkDatabase();
        } catch (ApiException | IllegalStateException e) {
            ready = false;
        }
        try {
            if (!consul.reportHealth(id, ready)) {
                consul.register(service, id, address);
                consul.reportHealth(id, ready);
            }
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Cannot report Worker readiness to Consul", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @PreDestroy
    void stop() {
        if (consul == null) {
            return;
        }
        try {
            consul.deregister(id);
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Cannot remove Worker registration; its health check will expire", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
