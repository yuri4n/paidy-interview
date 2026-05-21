package forex.http.rates

import forex.domain.Currency
import org.http4s.dsl.impl.QueryParamDecoderMatcher
import org.http4s.{ ParseFailure, QueryParamDecoder }

object QueryParams {

  private[http] implicit val currencyQueryParam: QueryParamDecoder[Currency] =
    QueryParamDecoder[String].emap(
      Currency
        .withNameInsensitiveEither(_)
        .left
        .map(e =>
          ParseFailure(
            e.notFoundName,
            s"Invalid currency ${e.notFoundName}, expected one of: ${e.enumValues.mkString(", ")}"
          )
        )
    )

  object FromQueryParam extends QueryParamDecoderMatcher[Currency]("from")
  object ToQueryParam extends QueryParamDecoderMatcher[Currency]("to")
}
