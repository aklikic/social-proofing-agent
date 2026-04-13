package com.example.socialproofing.api;

import akka.javasdk.annotations.Acl;
import akka.javasdk.annotations.http.HttpEndpoint;
import akka.javasdk.annotations.http.Put;
import akka.javasdk.client.ComponentClient;
import akka.javasdk.http.HttpResponses;
import akka.http.javadsl.model.HttpResponse;
import com.example.socialproofing.application.ProductEntity;

@HttpEndpoint("/products")
@Acl(allow = @Acl.Matcher(principal = Acl.Principal.ALL))
public class ProductEndpoint {

  private final ComponentClient componentClient;

  public ProductEndpoint(ComponentClient componentClient) {
    this.componentClient = componentClient;
  }

  public record UpdateProductRequest(String name, String category, int stockLevel) {}

  public record UpdateProductResponse(String productId, String name, String category, int stockLevel) {}

  @Put("/{productId}")
  public UpdateProductResponse updateProduct(String productId, UpdateProductRequest request) {
    componentClient
        .forEventSourcedEntity(productId)
        .method(ProductEntity::updateProduct)
        .invoke(new ProductEntity.UpdateProduct(request.name(), request.category(), request.stockLevel()));

    return new UpdateProductResponse(productId, request.name(), request.category(), request.stockLevel());
  }
}