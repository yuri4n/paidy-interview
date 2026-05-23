package forex.services.rates

import cats.Applicative
import forex.http.clients.OneTimeClient

import interpreters._

object Interpreters {
  def live[F[_]: Applicative](client: OneTimeClient[F]): Algebra[F] = new OneFrame[F](client)
}
