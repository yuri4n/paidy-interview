package forex.programs.rates

import forex.domain.Rate
import forex.services.rates.errors.{ Error => RatesServiceError }

object errors {

  sealed trait Error extends Exception
  object Error {
    final case class RateLookupFailed(msg: String)     extends Error
    final case class RateNotAvailable(pair: Rate.Pair) extends Error
    final case class UpstreamUnavailable(msg: String)  extends Error
  }

  def toProgramError(error: RatesServiceError): Error = error match {
    case RatesServiceError.OneFrameLookupFailed(msg) => Error.RateLookupFailed(msg)
    case RatesServiceError.UpstreamUnavailable(msg)  => Error.UpstreamUnavailable(msg)
  }
}
