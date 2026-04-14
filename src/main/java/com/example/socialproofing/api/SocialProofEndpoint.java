package com.example.socialproofing.api;

import akka.NotUsed;
import akka.http.javadsl.model.HttpResponse;
import akka.javasdk.annotations.Acl;
import akka.javasdk.annotations.http.Get;
import akka.javasdk.annotations.http.HttpEndpoint;
import akka.javasdk.client.ComponentClient;
import akka.javasdk.http.AbstractHttpEndpoint;
import akka.javasdk.http.HttpResponses;
import akka.javasdk.view.EntryWithMetadata;
import akka.stream.javadsl.Source;
import com.example.socialproofing.application.ProductEntity;
import com.example.socialproofing.application.SocialProofView;
import com.example.socialproofing.domain.CachedSocialProof;
import com.example.socialproofing.domain.Strategy;

import java.time.Instant;

@HttpEndpoint("/social-proof")
@Acl(allow = @Acl.Matcher(principal = Acl.Principal.ALL))
public class SocialProofEndpoint extends AbstractHttpEndpoint {

  private final ComponentClient componentClient;

  public SocialProofEndpoint(ComponentClient componentClient) {
    this.componentClient = componentClient;
  }

  public record SocialProofResponse(String productId, String message, String strategy, Instant generatedAt) {}

  @Get("/{productId}")
  public SocialProofResponse getSocialProof(String productId) {
    var cached = componentClient
        .forEventSourcedEntity(productId)
        .method(ProductEntity::getSocialProof)
        .invoke();

    return new SocialProofResponse(productId, cached.message(), cached.strategy().name(), cached.generatedAt());
  }

  @Get("/products")
  public SocialProofView.ProductPage getProducts() {
    var pageToken = requestContext().queryParams().getString("pageToken").orElse("");
    return componentClient
        .forView()
        .method(SocialProofView::getProductsPage)
        .invoke(new SocialProofView.PageRequest(pageToken));
  }

  @Get("/stream")
  public HttpResponse streamProducts() {
    Source<EntryWithMetadata<SocialProofView.ProductEntry>, NotUsed> source = componentClient
        .forView()
        .stream(SocialProofView::streamProducts)
        .entriesSource(requestContext().lastSeenSseEventId().map(Instant::parse));

    return HttpResponses.serverSentEventsForView(source);
  }
}