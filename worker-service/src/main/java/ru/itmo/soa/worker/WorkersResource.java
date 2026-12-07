package ru.itmo.soa.worker;

import jakarta.ejb.EJB;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.*;
import java.net.URI;
import java.util.*;
import ru.itmo.soa.common.WorkerOperations;
import ru.itmo.soa.common.Models.*;

@Path("/workers")
@Produces("application/xml")
public class WorkersResource {
    @EJB WorkerOperations workers;
    @Context UriInfo uri;
    @GET public Response list() {
        Map<String,List<String>> query=new LinkedHashMap<>();
        uri.getQueryParameters().forEach((name, values) -> query.put(name, new ArrayList<>(values)));
        var page=workers.list(query);
        return Response.ok(page).header("X-Total-Count",page.totalElements).header("X-Total-Pages",page.totalPages).build();
    }
    @POST @Consumes("application/xml") public Response create(WorkerInput input) {
        var worker=workers.create(input);
        return Response.created(URI.create(uri.getAbsolutePath() + "/" + worker.id)).entity(worker).build();
    }
    @GET @Path("/{id}") public Worker get(@PathParam("id") String id) { return workers.get(id); }
    @PUT @Path("/{id}") @Consumes("application/xml") public Worker update(@PathParam("id") String id,WorkerInput input) { return workers.update(id,input); }
    @DELETE @Path("/{id}") public Response delete(@PathParam("id") String id) { workers.delete(id); return Response.noContent().build(); }
    @GET @Path("/salary/sum") public SalarySum sum() { return workers.sum(); }
    @GET @Path("/salary/count-less-than") public WorkerCount count(@QueryParam("value") String value) { return workers.count(value); }
    @GET @Path("/salary/unique") public SalaryList unique() { return workers.unique(); }
}
