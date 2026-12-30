package ru.itmo.soa.worker;

import jakarta.inject.Inject;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.*;
import java.util.ArrayList;
import java.util.concurrent.CompletionStage;
import ru.itmo.soa.common.Models.*;
import ru.itmo.soa.soap.SoapTypes;
import ru.itmo.soa.soap.WorkerSoapPort;
import ru.itmo.soa.soap.WorkerSoapTypes.QueryParameter;

@Path("/workers")
@Produces("application/xml")
public class WorkersResource {
    @Inject WorkerSoapBridge soap;
    @Context UriInfo uri;

    @GET public CompletionStage<Response> list() {
        var parameters = new ArrayList<QueryParameter>();
        uri.getQueryParameters().forEach((name, values) -> values.forEach(value -> {
            var parameter = new QueryParameter();
            parameter.name = name;
            parameter.value = value;
            parameters.add(parameter);
        }));
        return soap.call(port -> port.listWorkers(parameters)).thenApply(page ->
            Response.ok(page.toDomain())
                .header("X-Total-Count", page.totalElements)
                .header("X-Total-Pages", page.totalPages)
                .build());
    }

    @POST @Consumes("application/xml")
    public CompletionStage<Response> create(WorkerInput input) {
        var location = uri.getAbsolutePathBuilder();
        return soap.call(port -> port.createWorker(SoapTypes.WorkerInput.from(input))).thenApply(worker ->
            Response.created(location.path(worker.id.toString()).build()).entity(worker.toDomain()).build());
    }

    @GET @Path("/{id}")
    public CompletionStage<Worker> get(@PathParam("id") String id) {
        return soap.call(port -> port.getWorker(id)).thenApply(SoapTypes.Worker::toDomain);
    }

    @PUT @Path("/{id}") @Consumes("application/xml")
    public CompletionStage<Worker> update(@PathParam("id") String id, WorkerInput input) {
        return soap.call(port -> port.updateWorker(id, SoapTypes.WorkerInput.from(input)))
            .thenApply(SoapTypes.Worker::toDomain);
    }

    @DELETE @Path("/{id}")
    public CompletionStage<Response> delete(@PathParam("id") String id) {
        return soap.call(port -> {
            port.deleteWorker(id);
            return Response.noContent().build();
        });
    }

    @GET @Path("/salary/sum")
    public CompletionStage<SalarySum> sum() {
        return soap.call(WorkerSoapPort::sumSalaries).thenApply(SalarySum::new);
    }

    @GET @Path("/salary/count-less-than")
    public CompletionStage<WorkerCount> count(@QueryParam("value") String value) {
        return soap.call(port -> port.countWorkersWithSalaryLessThan(value)).thenApply(WorkerCount::new);
    }

    @GET @Path("/salary/unique")
    public CompletionStage<SalaryList> unique() {
        return soap.call(WorkerSoapPort::getUniqueSalaries).thenApply(salaries -> salaries.toDomain());
    }
}
