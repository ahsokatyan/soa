package ru.itmo.soa.worker;

import jakarta.ejb.EJB;
import jakarta.ws.rs.*;
import ru.itmo.soa.common.WorkerOperations;
import ru.itmo.soa.common.Models.*;

@Path("/internal") @Produces("application/xml")
public class InternalResource {
    @EJB WorkerOperations workers;
    @POST @Path("/move/{worker}/{from}/{to}")
    public Worker move(@HeaderParam("X-Internal-Token") String token,@PathParam("worker") String worker,@PathParam("from") String from,@PathParam("to") String to) {
        return workers.move(token,worker,from,to);
    }
    @POST @Path("/index/{org}/{coeff}")
    public IndexResult index(@HeaderParam("X-Internal-Token") String token,@PathParam("org") String org,@PathParam("coeff") String coeff) {
        return workers.index(token,org,coeff);
    }
}
