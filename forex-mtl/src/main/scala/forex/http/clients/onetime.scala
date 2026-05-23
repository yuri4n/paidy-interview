package forex.http.clients

import cats.data.NonEmptyList
import cats.effect.Concurrent
import cats.syntax.all._
import forex.config.OneFrameConfig
import io.circe
import org.http4s.circe.CirceEntityDecoder._
import org.http4s.client.Client
import org.http4s.{ Header, Headers, Request, Uri }
import org.typelevel.ci.CIString

import scala.util.control.NoStackTrace

trait OneTimeClient[F[_]] {
  def getRates(pairs: NonEmptyList[(String, String)]): F[OneTimeClient.Error Either NonEmptyList[OneTimeClient.Rate]]
}

object OneTimeClient {
  final case class Rate(from: String, to: String, bid: BigDecimal, ask: BigDecimal, price: BigDecimal)

  object Rate {
    implicit val decoder: io.circe.Decoder[Rate] = io.circe.generic.semiauto.deriveDecoder[Rate]
  }

  sealed trait Error extends NoStackTrace
  object Error {
    final case class Network(cause: Throwable) extends Error // connection refused, timeout
    final case class UnexpectedStatus(status: Int, body: String) extends Error // 4xx/5xx
    final case class DecodeFailure(reason: String) extends Error // 2xx but unparseable
  }

  def make[F[_]: Concurrent](cfg: OneFrameConfig, client: Client[F]): F[OneTimeClient[F]] = Uri
    .fromString(s"${cfg.protocol}://${cfg.host}:${cfg.port}")
    .liftTo[F]
    .map { baseUri =>
      new OneTimeClient[F] {

        def getRates(
            pairs: NonEmptyList[(String, String)]
        ): F[OneTimeClient.Error Either NonEmptyList[OneTimeClient.Rate]] = {
          val pairStrs = pairs.map { case (f, t) => s"$f$t" }.toList
          val request  = Request[F](
            uri = (baseUri / "rates").setQueryParams(Map("pair" -> pairStrs)),
            headers = Headers(Header.Raw(CIString("token"), cfg.token))
          )

          client
            .expect[NonEmptyList[OneTimeClient.Rate]](request)
            .attemptT
            .leftMap[OneTimeClient.Error] {
              case e: org.http4s.client.UnexpectedStatus =>
                OneTimeClient.Error.UnexpectedStatus(e.status.code, e.status.reason)
              case e: org.http4s.DecodeFailure => OneTimeClient.Error.DecodeFailure(e.getMessage)
              case e: circe.Error              => OneTimeClient.Error.DecodeFailure(e.getMessage)
              case e                           => OneTimeClient.Error.Network(e)
            }
            .value
        }
      }
    }
}
