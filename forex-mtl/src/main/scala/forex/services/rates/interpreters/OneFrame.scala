package forex.services.rates.interpreters

import cats.Applicative
import cats.data.NonEmptyList
import cats.syntax.all._
import forex.domain.{ Currency, Price, Rate, Timestamp }
import forex.http.clients.OneTimeClient
import forex.services.rates.{Algebra, errors}

final class OneFrame[F[_]: Applicative](client: OneTimeClient[F]) extends Algebra[F] {

  def getAll: F[Either[errors.Error, List[Rate]]] =
    client.getRates(OneFrame.allPairs).map {
      case Right(rates) => rates.toList.map(toDomain).asRight
      case Left(err)    => OneFrame.toServiceError(err).asLeft
    }

  private def toDomain(r: OneTimeClient.Rate): Rate =
    Rate(
      pair = Rate.Pair(Currency.withName(r.from), Currency.withName(r.to)),
      price = Price(r.price),
      timestamp = Timestamp.now
    )
}

object OneFrame {

  private val allPairs: NonEmptyList[(String, String)] =
    NonEmptyList.fromListUnsafe(
      for {
        from <- Currency.values.toList
        to <- Currency.values.toList
        if from != to
      } yield (from.entryName, to.entryName)
    )

  private def toServiceError(err: OneTimeClient.Error): errors.Error = err match {
    case OneTimeClient.Error.Network(cause)         => errors.Error.UpstreamUnavailable(cause.getMessage)
    case OneTimeClient.Error.UnexpectedStatus(s, b) => errors.Error.OneFrameLookupFailed(s"HTTP $s: $b")
    case OneTimeClient.Error.DecodeFailure(reason)  => errors.Error.OneFrameLookupFailed(s"decode: $reason")
  }
}
