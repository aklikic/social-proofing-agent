package com.example.socialproofing.api;

import akka.http.javadsl.model.HttpRequest;
import akka.http.javadsl.model.HttpResponse;
import akka.javasdk.annotations.Acl;
import akka.javasdk.annotations.http.Get;
import akka.javasdk.annotations.http.HttpEndpoint;
import akka.javasdk.http.HttpResponses;

@HttpEndpoint("/")
@Acl(allow = @Acl.Matcher(principal = Acl.Principal.ALL))
public class DemoUIEndpoint {

  @Get("/")
  public HttpResponse index() {
    return HttpResponses.staticResource("index.html");
  }

  @Get("/static/{path}")
  public HttpResponse staticResources(String path) {
    return HttpResponses.staticResource(path);
  }
}